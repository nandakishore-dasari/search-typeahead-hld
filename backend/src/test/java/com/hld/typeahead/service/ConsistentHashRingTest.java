package com.hld.typeahead.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

public class ConsistentHashRingTest {

    private ConsistentHashRing ring;
    private CacheNode node1;
    private CacheNode node2;
    private CacheNode node3;

    @BeforeEach
    public void setUp() {
        ring = new ConsistentHashRing(10); // 10 virtual nodes per physical node
        node1 = new CacheNode("node-1");
        node2 = new CacheNode("node-2");
        node3 = new CacheNode("node-3");
    }

    @Test
    public void testAddNodesAndVerifySize() {
        ring.addNode(node1);
        assertEquals(1, ring.getPhysicalNodes().size());
        assertEquals(10, ring.getRingSize());

        ring.addNode(node2);
        ring.addNode(node3);
        assertEquals(3, ring.getPhysicalNodes().size());
        assertEquals(30, ring.getRingSize());
    }

    @Test
    public void testRemoveNode() {
        ring.addNode(node1);
        ring.addNode(node2);
        assertEquals(20, ring.getRingSize());

        ring.removeNode(node1);
        assertEquals(1, ring.getPhysicalNodes().size());
        assertEquals(10, ring.getRingSize());
        assertFalse(ring.getPhysicalNodes().contains(node1));
    }

    @Test
    public void testRouteKeyToNode() {
        ring.addNode(node1);
        ring.addNode(node2);
        ring.addNode(node3);

        String key1 = "apple";
        String key2 = "banana";
        String key3 = "cherry";

        CacheNode routed1 = ring.getNode(key1);
        CacheNode routed2 = ring.getNode(key2);
        CacheNode routed3 = ring.getNode(key3);

        assertNotNull(routed1);
        assertNotNull(routed2);
        assertNotNull(routed3);

        // Routing must be deterministic
        assertEquals(routed1, ring.getNode(key1));
        assertEquals(routed2, ring.getNode(key2));
        assertEquals(routed3, ring.getNode(key3));
    }

    @Test
    public void testRouteEmptyRing() {
        assertNull(ring.getNode("any-key"));
    }
}
