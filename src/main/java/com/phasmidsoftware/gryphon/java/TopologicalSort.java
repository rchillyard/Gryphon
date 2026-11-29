/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.java;

import java.util.List;
import java.util.Optional;

/**
 * Java façade for topological sorting of directed acyclic graphs (DAGs).
 *
 * <p>A topological sort orders vertices such that for every directed edge
 * {@code u → v}, vertex {@code u} appears before {@code v} in the ordering.
 * Topological sort is only defined for DAGs — if the graph contains a cycle,
 * {@link #sort} returns {@link Optional#empty()}, and {@link #findCycle} will tell you which
 * cycle was responsible.</p>
 *
 * <p>The graph must be directed. Calling these methods on an undirected graph
 * will throw {@link IllegalStateException}.</p>
 *
 * <p><b>Usage example:</b>
 * <pre>{@code
 * Graph<String> g = Graph.directed();
 * g.addEdge("A", "B");
 * g.addEdge("A", "C");
 * g.addEdge("B", "D");
 * g.addEdge("C", "D");
 *
 * Optional<List<String>> order = TopologicalSort.sort(g);
 * // order: Optional[A, B, C, D] or Optional[A, C, B, D] (both valid)
 *
 * // Cyclic graph:
 * Graph<String> cyclic = Graph.directed();
 * cyclic.addEdge("A", "B");
 * cyclic.addEdge("B", "A");
 * TopologicalSort.sort(cyclic);  // Optional.empty()
 * }</pre>
 */
public class TopologicalSort {

    /**
     * Computes a topological ordering of the vertices in a directed graph.
     *
     * <p>Uses post-order DFS — each vertex appears in the result only after
     * all vertices reachable from it have been recorded.</p>
     *
     * <p><b>Which valid order you get varies, and there is no way to pin it.</b> A DAG
     * generally admits several topological orders and this returns one of them. Unlike
     * {@code bfs}, {@code dfs}, {@code dijkstra} and {@code prim}, there is no
     * {@code java.util.Random} overload — not because the result is fixed, but because a
     * generator could not reach it. The order comes from the graph's memoized topological
     * order, computed on first use and held in a lazily initialised field that takes no
     * generator.</p>
     *
     * <p>So: repeated calls on <b>one graph object</b> agree, while a rebuilt or re-parsed
     * graph may memoize a different valid order, and across runs of your program it is
     * arbitrary. If a test asserts a particular ordering, hold one graph object — or better,
     * assert the property that matters, namely that every edge runs forwards in the order.</p>
     *
     * @param <V>   the vertex type.
     * @param graph a directed graph.
     * @return {@code Optional} containing a topological ordering of all vertices,
     * or {@code Optional.empty()} if the graph contains a cycle.
     * @throws IllegalStateException if {@code graph} is undirected.
     */
    public static <V> Optional<List<V>> sort(Graph<V> graph) {
        if (!graph.isDirected())
            throw new IllegalStateException(
                    "TopologicalSort.sort requires a directed graph");
        return JavaFacadeBridge$.MODULE$.topologicalSort(graph.getScalaGraph());
    }

    /**
     * Returns {@code true} if the graph is a DAG (contains no directed cycle).
     *
     * <p>Convenience method — equivalent to {@code sort(graph).isPresent()}.</p>
     *
     * <p>This answer <b>is</b> invariant: whether a graph has a cycle is a property of the
     * graph, and only the emptiness of {@link #sort(Graph)} is read, never the order.</p>
     *
     * @param <V>   the vertex type.
     * @param graph a directed graph.
     * @return {@code true} if acyclic, {@code false} if cyclic.
     * @throws IllegalStateException if {@code graph} is undirected.
     */
    public static <V> boolean isDAG(Graph<V> graph) {
        return sort(graph).isPresent();
    }

    /**
     * Finds a directed cycle, if the graph has one.
     *
     * <p>{@link #sort(Graph)} and {@link #isDAG(Graph)} report <i>whether</i> a graph is cyclic;
     * this reports <i>which</i> cycle makes it so. Added in 1.16.0 — see issue #193. On the Scala
     * side the two are one method, {@code sort} returning an {@code Either} whose left-hand side
     * carries the cycle; Java has no {@code Either}, so {@code sort} is unchanged and the detail
     * is offered here instead.</p>
     *
     * <p>The list holds each vertex of the cycle <b>once</b>, with the edge from the last back to
     * the first closing it: {@code [3, 6, 0]} means {@code 3 → 6 → 0 → 3}. Which vertex comes
     * first is an artefact of where the search entered the cycle and means nothing, so two runs
     * that report rotations of one list have reported the same cycle.</p>
     *
     * <p>Where a graph has several cycles, which one is returned is arbitrary — it is a witness,
     * not a canonical answer. Unlike {@link #sort(Graph)}, however, this <b>is</b> stable for a
     * given graph: it takes no generator and does not read the shuffled adjacency iterator.</p>
     *
     * <p><b>Usage example:</b>
     * <pre>{@code
     * Graph<String> cyclic = Graph.directed();
     * cyclic.addEdge("A", "B");
     * cyclic.addEdge("B", "A");
     * TopologicalSort.findCycle(cyclic);  // Optional[[A, B]], i.e. A -> B -> A
     * }</pre>
     *
     * @param <V>   the vertex type.
     * @param graph a directed graph.
     * @return {@code Optional} containing the vertices of a cycle, or
     * {@code Optional.empty()} if the graph is acyclic.
     * @throws IllegalStateException if {@code graph} is undirected.
     */
    public static <V> Optional<List<V>> findCycle(Graph<V> graph) {
        if (!graph.isDirected())
            throw new IllegalStateException(
                    "TopologicalSort.findCycle requires a directed graph");
        return JavaFacadeBridge$.MODULE$.findCycle(graph.getScalaGraph());
    }

    // Not instantiable
    private TopologicalSort() {
    }
}