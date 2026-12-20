package com.phasmidsoftware.gryphon.java;

import java.util.AbstractList;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.RandomAccess;
import java.util.Set;
import java.util.function.Supplier;

/**
 * An immutable copy of a {@link WeightedGraph}'s edges and vertices, carrying the Scala graphs
 * built from it (#223).
 *
 * <p>The weighted algorithm façades hand the bridge a list of edges, and the bridge used to build
 * a Scala graph from that list on every call, then throw it away. A façade now passes one of
 * these instead. The bridge asks it for the graph, and it builds that graph on the first request
 * and keeps it. A {@code WeightedGraph} keeps its snapshot until it is mutated, so repeated calls
 * on an unchanged graph build it once.</p>
 *
 * <p>The snapshot is a list of the edges, so the bridge's signatures are unchanged, and any other
 * list still works: it is simply built from, as before. A snapshot cannot go stale: it copies
 * the edges and vertices when it is made, and a mutated graph makes a new one.</p>
 *
 * <p>The cached graphs are typed {@code Object} because the bridge, not this class, knows their
 * Scala types. Building one is idempotent, so two threads racing to build it do no harm: each
 * gets an equal graph, and one of them is kept.</p>
 *
 * @param <V> the vertex type.
 * @param <E> the edge attribute type.
 */
final class WeightedEdgeSnapshot<V, E> extends AbstractList<WeightedEdge<V, E>> implements RandomAccess {

    /**
     * @param edges    the edges, each stored once, as added; copied.
     * @param vertices every vertex, including any with no edges; copied.
     */
    WeightedEdgeSnapshot(List<WeightedEdge<V, E>> edges, Set<V> vertices) {
        this.edges = Collections.unmodifiableList(new ArrayList<>(edges));
        this.vertices = Collections.unmodifiableSet(new LinkedHashSet<>(vertices));
    }

    @Override
    public WeightedEdge<V, E> get(int index) {
        return edges.get(index);
    }

    @Override
    public int size() {
        return edges.size();
    }

    /**
     * @return every vertex of the graph, including any with no edges, which the edges alone
     * would lose.
     */
    Set<V> vertices() {
        return vertices;
    }

    /**
     * @param build builds the directed Scala graph; called at most once per snapshot, unless two
     *              threads race.
     * @return the directed Scala graph for these edges.
     */
    Object directedGraph(Supplier<Object> build) {
        Object g = directed;
        if (g == null) directed = g = build.get();
        return g;
    }

    /**
     * @param build builds the undirected Scala graph; called at most once per snapshot, unless two
     *              threads race.
     * @return the undirected Scala graph for these edges.
     */
    Object undirectedGraph(Supplier<Object> build) {
        Object g = undirected;
        if (g == null) undirected = g = build.get();
        return g;
    }

    private final List<WeightedEdge<V, E>> edges;
    private final Set<V> vertices;
    private volatile Object directed = null;
    private volatile Object undirected = null;
}
