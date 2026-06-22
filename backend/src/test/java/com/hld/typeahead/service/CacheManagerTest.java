package com.hld.typeahead.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

public class CacheManagerTest {

    private CacheManager cacheManager;
    private MetricsService metricsService;

    @BeforeEach
    public void setUp() {
        metricsService = new MetricsService();
        cacheManager = new CacheManager(metricsService);
        
        // Inject configuration property values manually for unit testing
        ReflectionTestUtils.setField(cacheManager, "virtualNodesPerNode", 10);
        ReflectionTestUtils.setField(cacheManager, "initialNodeIds", List.of("node-1", "node-2"));
        
        cacheManager.init();
    }

    @Test
    public void testGetAndPut() {
        String prefix = "test";
        List<String> suggestions = List.of("test-query-1", "test-query-2");

        // 1. Initial lookup is a miss
        assertNull(cacheManager.get(prefix));
        
        // 2. Put suggestions
        cacheManager.put(prefix, suggestions);

        // 3. Subsequent lookup is a hit
        List<String> cached = cacheManager.get(prefix);
        assertNotNull(cached);
        assertEquals(2, cached.size());
        assertEquals("test-query-1", cached.get(0));

        // 4. Verify metrics
        Map<String, Object> report = metricsService.getMetricsReport();
        assertEquals(1L, report.get("cacheHits"));
        assertEquals(1L, report.get("cacheMisses"));
    }

    @Test
    public void testInvalidation() {
        String prefix = "banana";
        cacheManager.put(prefix, List.of("banana split"));
        assertNotNull(cacheManager.get(prefix));

        cacheManager.invalidate(prefix);
        assertNull(cacheManager.get(prefix));
    }

    @Test
    public void testKeyRedistributionOnAddNode() {
        // Put keys into existing nodes
        cacheManager.put("alpha", List.of("alpha query"));
        cacheManager.put("beta", List.of("beta query"));
        cacheManager.put("gamma", List.of("gamma query"));

        // Verify keys exist
        assertNotNull(cacheManager.get("alpha"));
        assertNotNull(cacheManager.get("beta"));
        assertNotNull(cacheManager.get("gamma"));

        // Scale out: Add a node
        cacheManager.addNode("node-3");

        // Keys must still be retrievable (redistribution should preserve data)
        assertNotNull(cacheManager.get("alpha"));
        assertNotNull(cacheManager.get("beta"));
        assertNotNull(cacheManager.get("gamma"));
    }

    @Test
    public void testKeyRedistributionOnRemoveNode() {
        cacheManager.put("apple", List.of("apple records"));
        assertNotNull(cacheManager.get("apple"));

        // Scale in: Remove node-1. Any keys routed there should be migrated.
        cacheManager.removeNode("node-1");

        // Key must still be accessible on the surviving ring node
        assertNotNull(cacheManager.get("apple"));
    }
}
