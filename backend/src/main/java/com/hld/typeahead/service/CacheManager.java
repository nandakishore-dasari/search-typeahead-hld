package com.hld.typeahead.service;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import jakarta.annotation.PostConstruct;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.logging.Logger;

/**
 * Service managing the simulated distributed cache layer.
 * Routes prefix reads and writes, handles cache misses, and simulates
 * consistent hashing key redistribution when nodes are added or removed.
 */
@Service
public class CacheManager {

    private static final Logger LOGGER = Logger.getLogger(CacheManager.class.getName());

    private ConsistentHashRing ring;
    private final Map<String, CacheNode> activeNodes; // Maps physical Node ID -> CacheNode instance
    private final MetricsService metricsService;

    @Value("${hld.cache.virtual-nodes-per-node:100}")
    private int virtualNodesPerNode;

    @Value("#{'${hld.cache.initial-nodes:cache-node-1,cache-node-2,cache-node-3}'.split(',')}")
    private List<String> initialNodeIds;

    public CacheManager(MetricsService metricsService) {
        this.metricsService = metricsService;
        this.activeNodes = new ConcurrentHashMap<>();
    }

    @PostConstruct
    public void init() {
        LOGGER.info("Initializing CacheManager with " + initialNodeIds.size() + " nodes and " + virtualNodesPerNode + " virtual nodes per node.");
        this.ring = new ConsistentHashRing(virtualNodesPerNode);

        for (String nodeId : initialNodeIds) {
            String trimmedId = nodeId.trim();
            if (!trimmedId.isEmpty()) {
                CacheNode node = new CacheNode(trimmedId);
                activeNodes.put(trimmedId, node);
                ring.addNode(node);
            }
        }
    }

    /**
     * Retrieve cache suggestions for a prefix. Routes search query to specific CacheNode.
     */
    public List<String> get(String prefix) {
        if (prefix == null) return null;
        String key = prefix.toLowerCase().trim();
        CacheNode targetNode = ring.getNode(key);
        
        if (targetNode == null) {
            metricsService.incrementCacheMisses();
            return null;
        }

        List<String> suggestions = targetNode.get(key);
        if (suggestions != null) {
            metricsService.incrementCacheHits();
            LOGGER.info(String.format("Cache HIT for prefix '%s' on node '%s'", key, targetNode.getNodeId()));
        } else {
            metricsService.incrementCacheMisses();
            LOGGER.info(String.format("Cache MISS for prefix '%s' on node '%s'", key, targetNode.getNodeId()));
        }
        return suggestions;
    }

    /**
     * Add or update cache suggestions for a prefix key. Routes key to its corresponding CacheNode.
     */
    public void put(String prefix, List<String> suggestions) {
        if (prefix == null || suggestions == null) return;
        String key = prefix.toLowerCase().trim();
        CacheNode targetNode = ring.getNode(key);
        
        if (targetNode != null) {
            targetNode.put(key, suggestions);
            LOGGER.info(String.format("Populated cache key '%s' on node '%s'", key, targetNode.getNodeId()));
        }
    }

    /**
     * Invalidate a prefix cache entry by routing it to its server and deleting it.
     */
    public void invalidate(String prefix) {
        if (prefix == null) return;
        String key = prefix.toLowerCase().trim();
        CacheNode targetNode = ring.getNode(key);
        
        if (targetNode != null) {
            targetNode.invalidate(key);
            LOGGER.info(String.format("Invalidated cache key '%s' on node '%s'", key, targetNode.getNodeId()));
        }
    }

    /**
     * Add a new physical CacheNode to the cluster, trigger key redistribution on the ring.
     */
    public void addNode(String nodeId) {
        String trimmedId = nodeId.trim();
        if (trimmedId.isEmpty() || activeNodes.containsKey(trimmedId)) {
            return;
        }

        LOGGER.info("Scaling out: Adding physical CacheNode '" + trimmedId + "'");
        CacheNode newNode = new CacheNode(trimmedId);
        activeNodes.put(trimmedId, newNode);
        ring.addNode(newNode);

        redistributeKeysAfterAddition(newNode);
    }

    /**
     * Remove a physical CacheNode from the cluster, trigger key redistribution to surviving nodes.
     */
    public void removeNode(String nodeId) {
        String trimmedId = nodeId.trim();
        CacheNode nodeToRemove = activeNodes.remove(trimmedId);
        
        if (nodeToRemove != null) {
            LOGGER.info("Scaling in: Removing physical CacheNode '" + trimmedId + "'");
            ring.removeNode(nodeToRemove);
            redistributeKeysAfterRemoval(nodeToRemove);
        }
    }

    /**
     * Scan other nodes and redistribute keys that now hash to the newly added node.
     */
    private void redistributeKeysAfterAddition(CacheNode newNode) {
        int keysRedistributedCount = 0;
        
        for (CacheNode existingNode : activeNodes.values()) {
            if (existingNode == newNode) {
                continue;
            }

            List<String> keysToMigrate = new ArrayList<>();
            Map<String, List<String>> storage = existingNode.getRawStorage();

            for (Map.Entry<String, List<String>> entry : storage.entrySet()) {
                String key = entry.getKey();
                CacheNode routedNode = ring.getNode(key);
                if (routedNode != null && routedNode.getNodeId().equals(newNode.getNodeId())) {
                    newNode.put(key, entry.getValue());
                    keysToMigrate.add(key);
                    keysRedistributedCount++;
                }
            }

            for (String key : keysToMigrate) {
                existingNode.invalidate(key);
            }
        }
        LOGGER.info(String.format("Key redistribution completed. Migrated %d keys to new node '%s'", 
                keysRedistributedCount, newNode.getNodeId()));
    }

    /**
     * Takes keys from a decommissioned node and re-routes them to the surviving active nodes.
     */
    private void redistributeKeysAfterRemoval(CacheNode removedNode) {
        int keysRedistributedCount = 0;
        Map<String, List<String>> storage = removedNode.getRawStorage();

        for (Map.Entry<String, List<String>> entry : storage.entrySet()) {
            String key = entry.getKey();
            CacheNode routedNode = ring.getNode(key);
            if (routedNode != null) {
                routedNode.put(key, entry.getValue());
                keysRedistributedCount++;
            }
        }
        LOGGER.info(String.format("Key redistribution completed. Re-routed %d keys from removed node '%s'", 
                keysRedistributedCount, removedNode.getNodeId()));
    }

    /**
     * Get statistics and status reports for all active cache nodes.
     */
    public List<Map<String, Object>> getCacheNodesStatus() {
        List<Map<String, Object>> statusList = new ArrayList<>();
        for (CacheNode node : activeNodes.values()) {
            Map<String, Object> nodeStats = new HashMap<>();
            nodeStats.put("nodeId", node.getNodeId());
            nodeStats.put("hits", node.getHits());
            nodeStats.put("misses", node.getMisses());
            nodeStats.put("size", node.getStorageSize());
            statusList.add(nodeStats);
        }
        return statusList;
    }

    /**
     * Clear all caches on all active nodes.
     */
    public void clearAllCaches() {
        LOGGER.info("Clearing all cache nodes.");
        for (CacheNode node : activeNodes.values()) {
            node.clear();
        }
    }
}
