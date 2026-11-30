/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.MSTEdgeList

import com.phasmidsoftware.gryphon.adjunct.{Connectivity, UndirectedEdge, UndirectedGraph}
import com.phasmidsoftware.gryphon.core.*

/**
 * Computes the minimum spanning tree of an undirected weighted graph using Kruskal's algorithm.
 * See [Krusal's Algorithm](https://en.wikipedia.org/wiki/Kruskal%27s_algorithm).
 *
 * The complexity of this implementation is O(E log E), where E is the number of edges
 * because the time is dominated by the sorting step.
 *
 * The algorithm:
 *   1. Sort all edges by weight (ascending).
 *   2. Iterate through edges; for each edge (u, v, w): if u and v are not yet connected,
 *      add the edge to the MST and union their components.
 *   3. Stop when N-1 edges have been added (MST is complete).
 *
 * Uses `WeightedUnionFind` for O(log n) connectivity queries and unions.
 * Somewhat wastefully sorts all edges before starting. 
 * A priority queue would be more efficient in the average case,
 * but would not improve the worst case.
 *
 * NOTE: intended for undirected weighted graphs only.
 */
// The implementation lives here; the entry point is on the problem object -- see #171.
// Named for the algorithm because that is what it IS, and private because that is not
// how a caller should reach it: `MST.kruskal`, `ShortestPaths.bellmanFord` and the rest
// say which problem is being solved, which is the decision a caller actually makes.
private[traverse] object Kruskal:

  /**
   * Computes the MST of `graph` using Kruskal's algorithm.
   *
   * @param graph the undirected weighted graph.
   * @tparam V the vertex attribute type.
   * @tparam E the edge weight type; must be `Ordering`.
   * @return a `Seq[Edge[V, E]]` — the MST edges in the order they were added, which for Kruskal
   *         is ascending weight order. On a disconnected graph this is the minimum spanning
   *         FOREST: there is no early exit, so every edge is considered and those joining
   *         distinct components are kept. See #117, and note that adding the usual "stop at
   *         `order - 1` edges" optimisation would break that.
   * @note Result: invariant. Measured on a cycle whose weights are ALL tied,
   *       where any spanning subset is an MST: forty seeds, one answer. Kruskal sorts
   *       `graph.edges`, which is not shuffled, and never consults an adjacency iterator.
   */
  def mst[V, E: {Ordering}](graph: UndirectedGraph[V, E]): MSTEdgeList[V, E] =
    val vertices = graph.vertexMap.keySet.toSeq

    // Seed `ConnectivityLazy` (aka `WeightedUnionFind`) with all vertices as singleton components.
    val wuf0 = Connectivity.createLazy(vertices *)

    // Collect and sort all edges by weight ascending.
    val sortedEdges: Seq[UndirectedEdge[V, E]] =
      graph.edges.collect { case e: UndirectedEdge[V, E] @unchecked => e }
              .toSeq
              .sortBy(_.attribute)

    // Fold over sorted edges, adding each to the MST if it connects two components.
    val (_, mstEdges) = sortedEdges.foldLeft((wuf0, Seq.empty[Edge[V, E]])) {
      case ((wuf, mst), edge) =>
        val u = edge.white
        val v = edge.black
        if wuf.isConnected(u, v) then (wuf, mst)
        else (wuf.connect(u, v), mst :+ edge)
    }

    MSTEdgeList(mstEdges.toList)
