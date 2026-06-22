package com.hld.typeahead.service;

import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Service collecting and calculating performance metrics for the High-Level Design evaluation.
 * Tracks cache hit rates, database operations, throughput, and P95 request latency.
 */
@Service
public class MetricsService {

    private final AtomicLong cacheHits = new AtomicLong(0);
    private final AtomicLong cacheMisses = new AtomicLong(0);
    private final AtomicLong dbReads = new AtomicLong(0);
    private final AtomicLong dbWrites = new AtomicLong(0);
    private final AtomicLong searchesProcessed = new AtomicLong(0);
    private final AtomicLong batchFlushes = new AtomicLong(0);

    // Sliding window of the last 1000 request latencies to compute P95 latency
    private final List<Long> latencyWindow = Collections.synchronizedList(new ArrayList<>());
    private static final int LATENCY_WINDOW_MAX_SIZE = 1000;

    /**
     * Increment Cache Hit counter.
     */
    public void incrementCacheHits() {
        cacheHits.incrementAndGet();
    }

    /**
     * Increment Cache Miss counter.
     */
    public void incrementCacheMisses() {
        cacheMisses.incrementAndGet();
    }

    /**
     * Increment Database Read counter.
     */
    public void incrementDbReads() {
        dbReads.incrementAndGet();
    }

    /**
     * Increment Database Write counter.
     */
    public void incrementDbWrites(long count) {
        dbWrites.addAndGet(count);
    }

    /**
     * Increment total number of searches executed by users.
     */
    public void incrementSearchesProcessed() {
        searchesProcessed.incrementAndGet();
    }

    /**
     * Increment the number of times batch buffer flushing occurred.
     */
    public void incrementBatchFlushes() {
        batchFlushes.incrementAndGet();
    }

    /**
     * Record a suggestion query latency in milliseconds.
     */
    public void recordSuggestionLatency(long latencyMs) {
        synchronized (latencyWindow) {
            if (latencyWindow.size() >= LATENCY_WINDOW_MAX_SIZE) {
                latencyWindow.remove(0);
            }
            latencyWindow.add(latencyMs);
        }
    }

    /**
     * Calculate and return all system metrics.
     */
    public Map<String, Object> getMetricsReport() {
        Map<String, Object> report = new HashMap<>();
        long hits = cacheHits.get();
        long misses = cacheMisses.get();
        long totalCacheRequests = hits + misses;

        double hitRate = totalCacheRequests == 0 ? 0.0 : (double) hits / totalCacheRequests;

        report.put("cacheHits", hits);
        report.put("cacheMisses", misses);
        report.put("cacheHitRate", hitRate);
        report.put("dbReads", dbReads.get());
        report.put("dbWrites", dbWrites.get());
        report.put("searchesProcessed", searchesProcessed.get());
        report.put("batchFlushes", batchFlushes.get());
        report.put("p95LatencyMs", calculateP95Latency());
        report.put("averageLatencyMs", calculateAverageLatency());

        return report;
    }

    /**
     * Computes the 95th percentile latency of request execution.
     */
    private double calculateP95Latency() {
        List<Long> latencies;
        synchronized (latencyWindow) {
            if (latencyWindow.isEmpty()) {
                return 0.0;
            }
            latencies = new ArrayList<>(latencyWindow);
        }
        Collections.sort(latencies);
        int index = (int) Math.ceil(0.95 * latencies.size()) - 1;
        index = Math.max(0, Math.min(index, latencies.size() - 1));
        return latencies.get(index);
    }

    /**
     * Computes the average latency of request execution.
     */
    private double calculateAverageLatency() {
        List<Long> latencies;
        synchronized (latencyWindow) {
            if (latencyWindow.isEmpty()) {
                return 0.0;
            }
            latencies = new ArrayList<>(latencyWindow);
        }
        long sum = 0;
        for (long latency : latencies) {
            sum += latency;
        }
        return (double) sum / latencies.size();
    }

    /**
     * Resets all metric counters to zero.
     */
    public void reset() {
        cacheHits.set(0);
        cacheMisses.set(0);
        dbReads.set(0);
        dbWrites.set(0);
        searchesProcessed.set(0);
        batchFlushes.set(0);
        latencyWindow.clear();
    }
}
