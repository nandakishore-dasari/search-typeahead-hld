package com.hld.typeahead.service;

import com.hld.typeahead.entity.SearchQuery;
import com.hld.typeahead.repository.SearchQueryRepository;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;

import java.util.List;
import java.util.logging.Logger;
import java.util.stream.Collectors;

/**
 * Core Service orchestrating read queries for Search Typeahead Suggestions.
 * Implements low-latency cache-first lookup with database fallback and cache population.
 */
@Service
public class SearchService {

    private static final Logger LOGGER = Logger.getLogger(SearchService.class.getName());

    private final CacheManager cacheManager;
    private final SearchQueryRepository searchQueryRepository;
    private final MetricsService metricsService;

    public SearchService(CacheManager cacheManager,
                         SearchQueryRepository searchQueryRepository,
                         MetricsService metricsService) {
        this.cacheManager = cacheManager;
        this.searchQueryRepository = searchQueryRepository;
        this.metricsService = metricsService;
    }

    /**
     * Fetch suggestion queries matching a prefix.
     * Follows cache-first strategy. On miss, queries DB, populates cache, and returns.
     */
    public List<String> getSuggestions(String prefix, int limit) {
        if (prefix == null || prefix.trim().isEmpty()) {
            return List.of();
        }
        
        long startTime = System.nanoTime();
        String normalizedPrefix = prefix.toLowerCase().trim();

        try {
            // 1. Attempt lookup from simulated distributed cache ring
            List<String> suggestions = cacheManager.get(normalizedPrefix);

            if (suggestions != null) {
                // Cache hit
                return suggestions.stream().limit(limit).collect(Collectors.toList());
            }

            // 2. Cache miss: Fall back to PostgreSQL database
            metricsService.incrementDbReads();
            LOGGER.info(String.format("Cache MISS for prefix '%s'. Falling back to database.", normalizedPrefix));
            
            List<SearchQuery> dbResults = searchQueryRepository
                .findByQueryStartingWithIgnoreCaseOrderBySearchCountDesc(
                    normalizedPrefix, 
                    PageRequest.of(0, limit * 2) // Fetch extra to have buffer for cache
                );

            List<String> queries = dbResults.stream()
                .map(SearchQuery::getQuery)
                .collect(Collectors.toList());

            // 3. Populate cache asynchronously/synchronously for subsequent requests
            cacheManager.put(normalizedPrefix, queries);

            return queries.stream().limit(limit).collect(Collectors.toList());

        } finally {
            long durationNs = System.nanoTime() - startTime;
            long durationMs = durationNs / 1_000_000;
            metricsService.recordSuggestionLatency(durationMs);
        }
    }
}
