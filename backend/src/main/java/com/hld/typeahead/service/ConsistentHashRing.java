package com.hld.typeahead.service;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Collection;
import java.util.Collections;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.SortedMap;
import java.util.TreeMap;
import java.util.concurrent.locks.ReadWriteLock;
import java.util.concurrent.locks.ReentrantReadWriteLock;

/**
 * Consistent Hash Ring implementation. Manages the circular ring mapping virtual node hash tokens
 * to physical CacheNode servers. Thread-safe using a ReadWriteLock.
 */
public class ConsistentHashRing {

    private final int virtualNodesCount;
    private final SortedMap<Long, CacheNode> ring;
    private final Set<CacheNode> physicalNodes;
    private final ReadWriteLock lock;

    public ConsistentHashRing(int virtualNodesCount) {
        this.virtualNodesCount = virtualNodesCount;
        this.ring = new TreeMap<>();
        this.physicalNodes = new HashSet<>();
        this.lock = new ReentrantReadWriteLock();
    }

    /**
     * Add a new physical CacheNode to the ring, generating virtual nodes for it.
     */
    public void addNode(CacheNode node) {
        lock.writeLock().lock();
        try {
            if (physicalNodes.add(node)) {
                for (int i = 0; i < virtualNodesCount; i++) {
                    String vnToken = node.getNodeId() + "-vn-" + i;
                    long hash = generateHash(vnToken);
                    ring.put(hash, node);
                }
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Remove a physical CacheNode and all its associated virtual nodes from the ring.
     */
    public void removeNode(CacheNode node) {
        lock.writeLock().lock();
        try {
            if (physicalNodes.remove(node)) {
                for (int i = 0; i < virtualNodesCount; i++) {
                    String vnToken = node.getNodeId() + "-vn-" + i;
                    long hash = generateHash(vnToken);
                    ring.remove(hash);
                }
            }
        } finally {
            lock.writeLock().unlock();
        }
    }

    /**
     * Look up the appropriate CacheNode for a given search query or prefix.
     */
    public CacheNode getNode(String key) {
        lock.readLock().lock();
        try {
            if (ring.isEmpty()) {
                return null;
            }
            long hash = generateHash(key);
            if (!ring.containsKey(hash)) {
                SortedMap<Long, CacheNode> tailMap = ring.tailMap(hash);
                hash = tailMap.isEmpty() ? ring.firstKey() : tailMap.firstKey();
            }
            return ring.get(hash);
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Get all active physical nodes currently registered on the ring.
     */
    public Collection<CacheNode> getPhysicalNodes() {
        lock.readLock().lock();
        try {
            return Collections.unmodifiableCollection(new HashSet<>(physicalNodes));
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Retrieve the size of the ring (number of active virtual nodes).
     */
    public int getRingSize() {
        lock.readLock().lock();
        try {
            return ring.size();
        } finally {
            lock.readLock().unlock();
        }
    }

    /**
     * Computes the uniform MD5 hash token (32-bit positive long integer) for a string key.
     */
    private long generateHash(String key) {
        try {
            MessageDigest md = MessageDigest.getInstance("MD5");
            byte[] digest = md.digest(key.getBytes(StandardCharsets.UTF_8));
            // Combine first 4 bytes of MD5 hash into a 32-bit unsigned long
            long hashValue = ((long) (digest[3] & 0xFF) << 24)
                           | ((long) (digest[2] & 0xFF) << 16)
                           | ((long) (digest[1] & 0xFF) << 8)
                           | ((long) (digest[0] & 0xFF));
            return hashValue & 0xFFFFFFFFL; // Mask to ensure positive 32-bit value
        } catch (NoSuchAlgorithmException e) {
            // Fall back to standard Java hashCode if MD5 is unavailable
            return ((long) key.hashCode()) & 0xFFFFFFFFL;
        }
    }
}
