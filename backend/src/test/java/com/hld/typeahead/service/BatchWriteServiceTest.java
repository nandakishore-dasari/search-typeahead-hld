package com.hld.typeahead.service;

import com.hld.typeahead.repository.SearchActivityRepository;
import com.hld.typeahead.repository.SearchQueryRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.Collections;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
public class BatchWriteServiceTest {

    @Mock
    private SearchQueryRepository searchQueryRepository;

    @Mock
    private SearchActivityRepository searchActivityRepository;

    @Mock
    private CacheManager cacheManager;

    private MetricsService metricsService;
    private BatchWriteService batchWriteService;

    @BeforeEach
    public void setUp() {
        metricsService = new MetricsService();
        batchWriteService = new BatchWriteService(
            searchQueryRepository,
            searchActivityRepository,
            metricsService,
            cacheManager
        );
        ReflectionTestUtils.setField(batchWriteService, "flushThreshold", 5);
    }

    @Test
    public void testBufferingSearchQuery() {
        batchWriteService.recordSearch("hello");
        batchWriteService.recordSearch("hello");
        batchWriteService.recordSearch("world");

        Map<String, Long> snapshot = batchWriteService.getBufferSnapshot();
        assertEquals(2, snapshot.size());
        assertEquals(2L, snapshot.get("hello"));
        assertEquals(1L, snapshot.get("world"));
        assertEquals(3L, batchWriteService.getBufferTotalCount());
    }

    @Test
    public void testThresholdFlush() {
        // Arrange - threshold is set to 5
        // Expecting database upserts to happen on the 5th item
        when(searchQueryRepository.upsertQueryCount(anyString(), anyLong())).thenReturn(1);
        when(searchActivityRepository.saveAll(any())).thenReturn(Collections.emptyList());

        // Act
        batchWriteService.recordSearch("test");
        batchWriteService.recordSearch("test");
        batchWriteService.recordSearch("test");
        batchWriteService.recordSearch("test");
        
        // No DB operations yet (total is 4)
        verify(searchQueryRepository, never()).upsertQueryCount(anyString(), anyLong());

        // 5th write triggers threshold flush
        batchWriteService.recordSearch("test");

        // Assert
        verify(searchQueryRepository, times(1)).upsertQueryCount("test", 5L);
        verify(cacheManager, times(1)).invalidate("test");
        assertEquals(0L, batchWriteService.getBufferTotalCount());
    }

    @Test
    public void testPeriodicFlush() {
        // Arrange
        when(searchQueryRepository.upsertQueryCount(anyString(), anyLong())).thenReturn(1);
        when(searchActivityRepository.saveAll(any())).thenReturn(Collections.emptyList());

        batchWriteService.recordSearch("hello");
        batchWriteService.recordSearch("world");
        
        // Assert before flush
        verify(searchQueryRepository, never()).upsertQueryCount(anyString(), anyLong());

        // Act - Trigger manual periodic flush
        batchWriteService.periodicFlush();

        // Assert
        verify(searchQueryRepository, times(1)).upsertQueryCount("hello", 1L);
        verify(searchQueryRepository, times(1)).upsertQueryCount("world", 1L);
        verify(cacheManager, times(1)).invalidate("hello");
        verify(cacheManager, times(1)).invalidate("world");
        assertEquals(0L, batchWriteService.getBufferTotalCount());
    }
}
