package com.hld.typeahead.service;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * Class simulating an individual physical Cache Node in our distributed caching layer.
 * Manages prefix-to-suggestion-list mappings with thread-safe storage and local metrics.
 */
public class CacheNode {

    private final String nodeId;
    private final Map<String, List<String>> storage;
    private final AtomicLong hits;
    private final AtomicLong misses;

    public CacheNode(String nodeId) {
        this.nodeId = nodeId;
        this.storage = new ConcurrentHashMap<>();
        this.hits = new AtomicLong(0);
        this.misses = new AtomicLong(0);
    }

    /**
     * Retrieve suggestions for a prefix from this node.
     */
    public List<String> get(String prefix) {
        List<String> result = storage.get(prefix);
        if (result != null) {
            hits.incrementAndGet();
        } else {
            misses.incrementAndGet();
        }
        return result;
    }

    /**
     * Store suggestions for a prefix in this node's cache storage.
     */
    public void put(String prefix, List<String> suggestions) {
        storage.put(prefix, suggestions);
    }

    /**
     * Invalidate/remove a specific prefix key from this cache node.
     */
    public void invalidate(String prefix) {
        storage.remove(prefix);
    }

    /**
     * Clear all cached data inside this node.
     */
    public void clear() {
        storage.clear();
    }

    // Getters and Metrics
    public String getNodeId() {
        return nodeId;
    }

    public long getHits() {
        return hits.get();
    }

    public long getMisses() {
        return misses.get();
    }

    public int getStorageSize() {
        return storage.size();
    }

    public Map<String, List<String>> getRawStorage() {
        return storage;
    }
}
