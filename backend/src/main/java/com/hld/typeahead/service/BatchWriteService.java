package com.hld.typeahead.service;

import com.hld.typeahead.entity.SearchActivity;
import com.hld.typeahead.repository.SearchActivityRepository;
import com.hld.typeahead.repository.SearchQueryRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.locks.Lock;
import java.util.concurrent.locks.ReentrantLock;
import java.util.logging.Logger;

/**
 * Service managing the SearchBuffer and BatchFlushScheduler.
 * Buffers search query write requests in memory, performing bulk upserts
 * to the database on reaching either a count threshold or time limit.
 */
@Service
public class BatchWriteService {

    private static final Logger LOGGER = Logger.getLogger(BatchWriteService.class.getName());

    private final SearchQueryRepository searchQueryRepository;
    private final SearchActivityRepository searchActivityRepository;
    private final MetricsService metricsService;
    private final CacheManager cacheManager;

    private final ConcurrentHashMap<String, AtomicLong> buffer;
    private final Lock flushLock;

    @Value("${hld.batch.flush-threshold:100}")
    private int flushThreshold;

    public BatchWriteService(SearchQueryRepository searchQueryRepository,
                             SearchActivityRepository searchActivityRepository,
                             MetricsService metricsService,
                             CacheManager cacheManager) {
        this.searchQueryRepository = searchQueryRepository;
        this.searchActivityRepository = searchActivityRepository;
        this.metricsService = metricsService;
        this.cacheManager = cacheManager;
        this.buffer = new ConcurrentHashMap<>();
        this.flushLock = new ReentrantLock();
    }

    /**
     * Record a search execution. Increments the write buffer.
     * Triggers a threshold-based flush if the total buffered updates exceed limits.
     */
    public void recordSearch(String query) {
        if (query == null || query.trim().isEmpty()) {
            return;
        }
        String normalizedQuery = query.toLowerCase().trim();
        
        // 1. Buffer the increment
        buffer.computeIfAbsent(normalizedQuery, q -> new AtomicLong(0)).incrementAndGet();
        metricsService.incrementSearchesProcessed();

        // 2. Check if total buffer count exceeds threshold
        long currentTotal = getBufferTotalCount();
        if (currentTotal >= flushThreshold) {
            LOGGER.info("Buffer count (" + currentTotal + ") reached threshold (" + flushThreshold + "). Triggering threshold flush.");
            triggerFlush();
        }
    }

    /**
     * Periodically flush the buffer contents at configured fixed delay intervals.
     */
    @Scheduled(fixedDelayString = "${hld.batch.flush-interval-ms:5000}")
    public void periodicFlush() {
        long count = getBufferTotalCount();
        if (count > 0) {
            LOGGER.info("Scheduled interval reached with " + count + " buffered items. Triggering periodic flush.");
            triggerFlush();
        }
    }

    /**
     * Core flushing function that extracts values from buffer and writes them to the DB.
     */
    public void triggerFlush() {
        if (buffer.isEmpty()) {
            return;
        }

        // Use lock to ensure only one flush runs at a time
        if (!flushLock.tryLock()) {
            LOGGER.info("Another flush is already in progress. Skipping.");
            return;
        }

        try {
            // Extract and reset the buffer contents
            Map<String, Long> updates = new HashMap<>();
            buffer.forEach((key, counter) -> {
                long count = counter.getAndSet(0);
                if (count > 0) {
                    updates.put(key, count);
                }
            });

            if (updates.isEmpty()) {
                return;
            }

            LOGGER.info("Flushing batch write buffer with " + updates.size() + " unique queries to database.");
            
            // 1. Bulk Upsert search_query counts
            int queryUpdates = 0;
            for (Map.Entry<String, Long> entry : updates.entrySet()) {
                queryUpdates += searchQueryRepository.upsertQueryCount(entry.getKey(), entry.getValue());
                // Invalidate this prefix in the cache ring to force updates on subsequent suggestions
                cacheManager.invalidate(entry.getKey());
            }

            // 2. Bulk Insert search_activity logs for trending statistics
            List<SearchActivity> activities = new ArrayList<>();
            LocalDateTime now = LocalDateTime.now();
            for (Map.Entry<String, Long> entry : updates.entrySet()) {
                for (int i = 0; i < entry.getValue(); i++) {
                    activities.add(new SearchActivity(entry.getKey(), now));
                }
            }
            searchActivityRepository.saveAll(activities);

            // 3. Update metrics
            metricsService.incrementDbWrites(queryUpdates + activities.size());
            metricsService.incrementBatchFlushes();

            // Clear buffer keys with 0 count to keep map footprint small
            buffer.entrySet().removeIf(entry -> entry.getValue().get() == 0);

            LOGGER.info("Batch flush completed successfully. DB Writes registered: " + (queryUpdates + activities.size()));

        } catch (Exception e) {
            LOGGER.severe("Error occurred during batch write flush: " + e.getMessage());
            e.printStackTrace();
        } finally {
            flushLock.unlock();
        }
    }

    /**
     * Get the total sum of counts currently accumulated in the buffer.
     */
    public long getBufferTotalCount() {
        return buffer.values().stream().mapToLong(AtomicLong::get).sum();
    }

    /**
     * Helper to read the current state of the buffer.
     */
    public Map<String, Long> getBufferSnapshot() {
        Map<String, Long> snapshot = new HashMap<>();
        buffer.forEach((k, v) -> {
            long val = v.get();
            if (val > 0) {
                snapshot.put(k, val);
            }
        });
        return snapshot;
    }
}
