package com.hld.typeahead.service;

import com.hld.typeahead.dto.TrendingQuery;
import com.hld.typeahead.entity.SearchQuery;
import com.hld.typeahead.repository.SearchActivityRepository;
import com.hld.typeahead.repository.SearchQueryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.logging.Logger;

/**
 * Service managing trending queries.
 * Ranks terms using the formula: Score = 0.7 * HistoricalCount + 0.3 * RecentCount.
 * Manages database pruning of activity records beyond the 24-hour window.
 */
@Service
public class TrendingService {

    private static final Logger LOGGER = Logger.getLogger(TrendingService.class.getName());

    private final SearchQueryRepository searchQueryRepository;
    private final SearchActivityRepository searchActivityRepository;
    private final MetricsService metricsService;

    @Value("${hld.trending.activity-window-hours:24}")
    private int activityWindowHours;

    public TrendingService(SearchQueryRepository searchQueryRepository,
                           SearchActivityRepository searchActivityRepository,
                           MetricsService metricsService) {
        this.searchQueryRepository = searchQueryRepository;
        this.searchActivityRepository = searchActivityRepository;
        this.metricsService = metricsService;
    }

    /**
     * Compute and retrieve the Top-K trending queries using weighted rankings.
     */
    public List<TrendingQuery> getTopKTrending(int k) {
        LocalDateTime since = LocalDateTime.now().minusHours(activityWindowHours);
        
        // 1. Fetch top active queries from the sliding window (limit to twice K to ensure proper sorting)
        metricsService.incrementDbReads();
        List<Object[]> recentQueries = searchActivityRepository.findTopRecentQueries(since, PageRequest.of(0, k * 2));
        
        List<TrendingQuery> trendingList = new ArrayList<>();
        Set<String> processedQueries = new HashSet<>();

        // 2. Compute weighted scores for recent queries
        for (Object[] row : recentQueries) {
            String query = (String) row[0];
            long recentCount = ((Number) row[1]).longValue();
            
            metricsService.incrementDbReads();
            Optional<SearchQuery> historicalOpt = searchQueryRepository.findByQuery(query);
            long historicalCount = historicalOpt.map(SearchQuery::getSearchCount).orElse(0L);

            double score = calculateScore(historicalCount, recentCount);
            trendingList.add(new TrendingQuery(query, historicalCount, recentCount, score));
            processedQueries.add(query);
        }

        // 3. Fallback: If we have less than K trending searches, fill with top historical searches
        if (trendingList.size() < k) {
            metricsService.incrementDbReads();
            List<SearchQuery> topHistorical = searchQueryRepository.findAll(
                PageRequest.of(0, k * 2)
            ).getContent(); // Note: SearchQuery has sorting implicitly, or we fetch top sorted in DB
            
            // Re-fetch sorted by count desc
            List<SearchQuery> sortedHistorical = searchQueryRepository.findByQueryStartingWithIgnoreCaseOrderBySearchCountDesc(
                "", PageRequest.of(0, k * 2)
            );

            for (SearchQuery sq : sortedHistorical) {
                if (trendingList.size() >= k) {
                    break;
                }
                if (!processedQueries.contains(sq.getQuery())) {
                    long recentCount = 0; // No recent activity in the last 24 hours
                    double score = calculateScore(sq.getSearchCount(), recentCount);
                    trendingList.add(new TrendingQuery(sq.getQuery(), sq.getSearchCount(), recentCount, score));
                    processedQueries.add(sq.getQuery());
                }
            }
        }

        // 4. Sort by the weighted score in descending order and limit to K
        trendingList.sort(Comparator.comparingDouble(TrendingQuery::getScore).reversed());
        
        return trendingList.subList(0, Math.min(k, trendingList.size()));
    }

    /**
     * Compute the weighted popularity ranking score.
     * Score = 0.7 * HistoricalCount + 0.3 * RecentCount
     */
    private double calculateScore(long historical, long recent) {
        return (0.7 * historical) + (0.3 * recent);
    }

    /**
     * Background daemon scheduling table maintenance to delete activities older than 24 hours.
     * Runs hourly (3,600,000 milliseconds delay).
     */
    @Scheduled(fixedRate = 3600000)
    public void pruneExpiredActivities() {
        LocalDateTime limit = LocalDateTime.now().minusHours(activityWindowHours);
        LOGGER.info("Pruning search activity logs older than " + limit);
        try {
            searchActivityRepository.pruneActivitiesOlderThan(limit);
        } catch (Exception e) {
            LOGGER.severe("Failed to prune search activities: " + e.getMessage());
        }
    }
}
