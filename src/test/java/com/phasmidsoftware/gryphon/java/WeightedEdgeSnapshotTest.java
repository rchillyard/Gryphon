/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.java;

import com.phasmidsoftware.gryphon.core.AbstractGraph;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.*;

/**
 * An unchanged {@link WeightedGraph} is turned into a Scala graph once, not on every algorithm
 * call (#223).
 */
public class WeightedEdgeSnapshotTest {

    private static WeightedGraph<String, Double> triangle() {
        WeightedGraph<String, Double> g = WeightedGraph.directedWeighted();
        g.addEdge(new WeightedEdge<>("A", "B", 1.0));
        g.addEdge(new WeightedEdge<>("B", "C", 2.0));
        g.addEdge(new WeightedEdge<>("A", "C", 5.0));
        return g;
    }

    /** A supplier that fails the test if the snapshot asks it to build. */
    private static Supplier<Object> mustNotBuild() {
        return () -> fail("the snapshot rebuilt a graph it should have kept");
    }

    @Test
    public void anUnchangedGraphKeepsItsSnapshot() {
        WeightedGraph<String, Double> g = triangle();
        assertSame(g.edgeSnapshot(), g.edgeSnapshot());
    }

    @Test
    public void addingAnEdgeReplacesTheSnapshot() {
        WeightedGraph<String, Double> g = triangle();
        WeightedEdgeSnapshot<String, Double> before = g.edgeSnapshot();
        g.addEdge(new WeightedEdge<>("C", "D", 1.0));
        WeightedEdgeSnapshot<String, Double> after = g.edgeSnapshot();
        assertNotSame(before, after);
        assertEquals(3, before.size(), "an old snapshot does not change");
        assertEquals(4, after.size());
    }

    @Test
    public void addingAVertexReplacesTheSnapshot() {
        WeightedGraph<String, Double> g = triangle();
        WeightedEdgeSnapshot<String, Double> before = g.edgeSnapshot();
        g.addVertex("Z");
        assertNotSame(before, g.edgeSnapshot());
        assertTrue(g.edgeSnapshot().vertices().contains("Z"));
        assertFalse(before.vertices().contains("Z"));
    }

    @Test
    public void aSnapshotBuildsEachGraphOnce() {
        WeightedEdgeSnapshot<String, Double> s = triangle().edgeSnapshot();
        AtomicInteger builds = new AtomicInteger();
        Object first = s.directedGraph(() -> {
            builds.incrementAndGet();
            return new Object();
        });
        assertSame(first, s.directedGraph(mustNotBuild()));
        assertEquals(1, builds.get());
    }

    @Test
    public void dijkstraBuildsTheScalaGraphOnceForAnUnchangedGraph() {
        WeightedGraph<String, Double> g = triangle();
        Object afterFirst = cachedDirected(g, () -> ShortestPaths.dijkstra(g, "A"));
        Object afterSecond = cachedDirected(g, () -> ShortestPaths.dijkstra(g, "A"));
        assertSame(afterFirst, afterSecond);
    }

    @Test
    public void theResultIsUnchangedByTheCache() {
        WeightedGraph<String, Double> g = triangle();
        var first = ShortestPaths.dijkstra(g, "A");
        var second = ShortestPaths.dijkstra(g, "A");
        assertEquals(first, second);
        assertEquals("B", second.get("C").from(), "A to C is cheaper through B");
    }

    @Test
    public void aGraphMutatedBetweenCallsIsSeenByTheNextCall() {
        WeightedGraph<String, Double> g = triangle();
        assertFalse(ShortestPaths.dijkstra(g, "A").containsKey("D"));
        g.addEdge(new WeightedEdge<>("C", "D", 1.0));
        assertTrue(ShortestPaths.dijkstra(g, "A").containsKey("D"));
    }

    @Test
    public void theCachedGraphKeepsAnIsolatedVertex() {
        WeightedGraph<String, Double> g = triangle();
        g.addVertex("Z");
        Object scala = cachedDirected(g, () -> ShortestPaths.dijkstra(g, "A"));
        assertEquals(4, ((AbstractGraph<?>) scala).order());
    }

    @Test
    public void weightedEdgesIsStillALiveView() {
        WeightedGraph<String, Double> g = triangle();
        List<WeightedEdge<String, Double>> view = g.weightedEdges();
        g.addEdge(new WeightedEdge<>("C", "D", 1.0));
        assertEquals(4, view.size());
    }

    /** Run `call`, then return the directed Scala graph the graph's snapshot has cached. */
    private static Object cachedDirected(WeightedGraph<String, Double> g, Runnable call) {
        call.run();
        return g.edgeSnapshot().directedGraph(mustNotBuild());
    }
}
