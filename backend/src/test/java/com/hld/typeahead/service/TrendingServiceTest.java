package com.hld.typeahead.service;

import com.hld.typeahead.dto.TrendingQuery;
import com.hld.typeahead.entity.SearchQuery;
import com.hld.typeahead.repository.SearchActivityRepository;
import com.hld.typeahead.repository.SearchQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Pageable;
import org.springframework.test.util.ReflectionTestUtils;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
public class TrendingServiceTest {

    @Mock
    private SearchQueryRepository searchQueryRepository;

    @Mock
    private SearchActivityRepository searchActivityRepository;

    private MetricsService metricsService;
    private TrendingService trendingService;

    @BeforeEach
    public void setUp() {
        metricsService = new MetricsService();
        trendingService = new TrendingService(searchQueryRepository, searchActivityRepository, metricsService);
        ReflectionTestUtils.setField(trendingService, "activityWindowHours", 24);
    }

    @Test
    public void testTrendingWeightedScore() {
        // Arrange
        // Return two queries active recently:
        // "java" with recent count 10
        // "spring" with recent count 5
        Object[] row1 = new Object[]{"java", 10L};
        Object[] row2 = new Object[]{"spring", 5L};
        when(searchActivityRepository.findTopRecentQueries(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(List.of(row1, row2));

        // Let historical counts be:
        // "java" historical count 20 -> Score = 0.7*20 + 0.3*10 = 14 + 3 = 17
        // "spring" historical count 100 -> Score = 0.7*100 + 0.3*5 = 70 + 1.5 = 71.5
        when(searchQueryRepository.findByQuery("java"))
                .thenReturn(Optional.of(new SearchQuery("java", 20L)));
        when(searchQueryRepository.findByQuery("spring"))
                .thenReturn(Optional.of(new SearchQuery("spring", 100L)));

        // Act
        List<TrendingQuery> trending = trendingService.getTopKTrending(2);

        // Assert
        assertEquals(2, trending.size());
        
        // "spring" should rank first despite lower recent count because of high historical count
        TrendingQuery first = trending.get(0);
        assertEquals("spring", first.getQuery());
        assertEquals(71.5, first.getScore(), 0.001);
        assertEquals(100L, first.getHistoricalCount());
        assertEquals(5L, first.getRecentCount());

        TrendingQuery second = trending.get(1);
        assertEquals("java", second.getQuery());
        assertEquals(17.0, second.getScore(), 0.001);
    }

    @Test
    public void testFallbackToHistorical() {
        // Arrange
        // No recent queries
        when(searchActivityRepository.findTopRecentQueries(any(LocalDateTime.class), any(Pageable.class)))
                .thenReturn(Collections.emptyList());

        // Top historical queries
        SearchQuery sq1 = new SearchQuery("postgres", 50L);
        SearchQuery sq2 = new SearchQuery("docker", 30L);
        
        // Mock the searchQueryRepository.findByQueryStartingWithIgnoreCaseOrderBySearchCountDesc
        when(searchQueryRepository.findByQueryStartingWithIgnoreCaseOrderBySearchCountDesc(eq(""), any(Pageable.class)))
                .thenReturn(List.of(sq1, sq2));

        // Act
        List<TrendingQuery> trending = trendingService.getTopKTrending(2);

        // Assert
        assertEquals(2, trending.size());
        assertEquals("postgres", trending.get(0).getQuery());
        assertEquals(35.0, trending.get(0).getScore(), 0.001); // 0.7 * 50 + 0.3 * 0 = 35.0
        assertEquals("docker", trending.get(1).getQuery());
    }
}
