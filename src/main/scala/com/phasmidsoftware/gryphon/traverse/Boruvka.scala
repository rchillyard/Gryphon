/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.MSTEdgeList

import cats.kernel.Monoid
import com.phasmidsoftware.gryphon.adjunct.{Connectivity, UndirectedEdge, UndirectedGraph}
import com.phasmidsoftware.gryphon.core.*
import scala.annotation.nowarn

/**
 * Computes the minimum spanning tree of an undirected weighted graph using Borůvka's algorithm.
 *
 * The algorithm (historically the oldest MST algorithm, 1926):
 *   1. Start with each vertex as its own component.
 *   2. For each component, find the minimum-weight edge crossing to another component.
 *   3. Add all such edges to the MST (merging components).
 *   4. Repeat until only one component remains.
 *
 * Each round halves the number of components, giving O(E log V) overall complexity.
 *
 * NOTE: this is a direct iterative algorithm and does not use the Visitor traversal engine.
 * The per-component minimum-edge scan in each round is embarrassingly parallel and is not
 * parallelised. It was made about twice as fast '''sequentially''' instead (#192); whether to
 * parallelise what is left is open, and the note on `cheapestCrossingEdges` carries the
 * measurements that bear on it (#75).
 *
 * NOTE: intended for undirected weighted graphs only.
 */
// The implementation lives here; the entry point is on the problem object -- see #171.
// Named for the algorithm because that is what it IS, and private because that is not
// how a caller should reach it: `MST.kruskal`, `ShortestPaths.bellmanFord` and the rest
// say which problem is being solved, which is the decision a caller actually makes.
private[traverse] object Boruvka:

  /**
   * Computes the MST of `graph` using Borůvka's algorithm.
   *
   * @param graph the undirected weighted graph.
   * @tparam V the vertex attribute type.
   * @tparam E the edge weight type; must have `Monoid` and `Ordering`.
   * @return a `Seq[Edge[V, E]]` — the MST edges in order of addition, consistent with `Kruskal.mst`.
   * @note Result: invariant. Measured as for `Kruskal.mst`, on fully tied weights.
   */
  @nowarn("msg=unused implicit parameter") // E needs a Monoid, as for Kruskal.mst, although Borůvka only compares weights
  def mst[V, E: {Monoid, Ordering}](graph: UndirectedGraph[V, E]): MSTEdgeList[V, E] =
    val vertices = graph.vertexMap.keySet.toSeq

    // Each vertex starts as its own component using optimized Connectivity
    val wc0: Connectivity[V] = Connectivity.createOptimized(vertices *)

    // Terminates when a round adds no edge, which proves every component is maximal.
    //
    // This used to terminate when exactly one component remained — `vertices.map(wc.getDisjointSet)
    // .toSet.size == 1` — which is only ever true of a CONNECTED graph. On a disconnected one it
    // did not terminate at all: once each component is internally spanned there are no crossing
    // edges, so `cheapest` is empty, nothing merges, and `loop` recurses with identical arguments.
    // Being @tailrec, it spun rather than overflowing the stack, so the symptom was a hang rather
    // than a failure. See #117.
    //
    // The no-progress test is correct for both cases: Borůvka adds at least one edge per round
    // while any crossing edge exists, so a round that adds none means every component is maximal.
    // On a connected graph that is the spanning tree and the behaviour is unchanged; on a
    // disconnected one it is the spanning forest. It also subsumes the old test — one component
    // means no crossing edges — so that O(V) scan is gone from every round.
    @scala.annotation.tailrec
    def loop(wc: Connectivity[V], mstEdges: Seq[Edge[V, E]]): Seq[Edge[V, E]] =
      val cheapest = cheapestCrossingEdges(graph, vertices, wc)
      val uniqueEdges = uniqueCrossingEdges(cheapest, wc).values
      val (wc1, mstEdges1) = mergeUniqueEdges(wc, mstEdges, uniqueEdges)
      if mstEdges1.size == mstEdges.size then mstEdges1
      else loop(wc1, mstEdges1)

    MSTEdgeList(loop(wc0, Seq.empty).toList)

  /**
   * Adds unique crossing edges to the current Minimum Spanning Tree (MST) and updates the
   * connectivity structure to reflect the new connections.
   *
   * For each edge in `uniqueEdges`, the method checks if the edge's endpoints belong to
   * different components. If they do, the edge is added to the MST and the components are merged.
   *
   * @param wc          the current connectivity state, represented as a disjoint-set structure.
   *                    This is used to determine whether two vertices are in the same connected component.
   * @param mstEdges    the sequence of edges that currently form the MST.
   * @param uniqueEdges the collection of unique edges to be considered. Each edge connects two vertices
   *                    in different components and contributes to forming the MST.
   * @tparam V the type of the vertices in the graph.
   * @tparam E the type of the edge weight, which must have a `Monoid` and `Ordering` instance.
   * @return a tuple containing the updated connectivity state and the updated sequence of MST edges.
   */
  private def mergeUniqueEdges[V, E](wc: Connectivity[V], mstEdges: Seq[Edge[V, E]], uniqueEdges: Iterable[Edge[V, E]]) =
    val (wc1, mstEdges1) = uniqueEdges.foldLeft((wc, mstEdges)) { case ((wcAcc, edges), edge) =>
      val u = edge.white
      val v = edge.black
      if wcAcc.isConnected(u, v) then (wcAcc, edges)
      else (wcAcc.connect(u, v), edges :+ edge)
    }
    (wc1, mstEdges1)

  /**
   * Creates a mapping of unique crossing edges between disjoint components in a graph.
   *
   * Each entry in the resulting map associates a pair of component roots (represented as a `Set[V]`)
   * with the cheapest edge connecting the corresponding components. A crossing edge is an edge that
   * links two vertices residing in different components as determined by the disjoint-set structure.
   *
   * Taking the '''cheapest''' of them, rather than merely a crossing one, is licensed by the '''cut
   * property''' (S&W §4.3): given any cut of a graph with distinct edge weights, the minimum-weight
   * crossing edge belongs to every minimum spanning tree. Kruskal and Prim each apply it to one cut
   * at a time; Borůvka applies it to the cut around every component at once, which is why a round
   * has no inter-component dependencies and #75 can consider parallelising it. This documentation
   * had used the conclusion without ever naming the premise (#189).
   *
   * This method requires the input map `cheapest` where each component's root vertex is mapped
   * to its cheapest crossing edge. It uses the `Connectivity` structure `wc` to evaluate the
   * disjoint components of vertices connected by an edge.
   *
   * @param cheapest a map where each key is a root vertex of a component, and the value is the
   *                 cheapest edge crossing out of that component.
   * @param wc       the current connectivity information represented as a disjoint-set structure,
   *                 which provides the root component for any given vertex.
   * @tparam V the vertex type in the graph.
   * @tparam E the edge type, which must support `Monoid` and `Ordering` instances.
   * @return a map whose keys are sets containing two component roots, and values are the cheapest
   *         edges connecting those components.
   */
  private def uniqueCrossingEdges[V, E](cheapest: Map[V, Edge[V, E]], wc: Connectivity[V]) =
    cheapest.map {
      case (root, edge) =>
        val otherRoot = if wc.getDisjointSet(edge.white) == root
        then wc.getDisjointSet(edge.black)
        else wc.getDisjointSet(edge.white)
        Set(root, otherRoot) -> edge
    }

  /**
   * For each component (identified by its root), find the minimum-weight edge crossing to a different component.
   *
   * This is the per-round embarrassingly parallel step: each vertex independently
   * inspects its crossing edges with no inter-vertex dependencies.
   *
   * ==The roots are hoisted (#192), and the parallel question is still open (#75)==
   *
   * `wc` does not change during a scan, so asking it for a vertex's root twice returns the same
   * answer twice. This used to ask once per vertex '''and once per edge end''', every round —
   * 30,000 edge-end lookups per round on the dense scale fixture where 1,000 would do. `root`
   * below is built once per round instead, which is exactly equivalent: same fold order, same
   * `minBy`, same tie-break, and path compression preserves roots. Measured at '''1.72x''' on the
   * sparse fixture and '''1.94x''' on the dense one, for a bit-for-bit identical edge list (#192).
   *
   * What remains of #75 is parallelism, and measuring moved it:
   *
   *   - '''The scan still dominates.''' 90% of a dense run even after the hoist, so the Amdahl
   *     ceiling on eight cores is around 5x. Worth having.
   *   - '''`ConnectivityOptimized` is no longer an objection.''' The standing note said a parallel
   *     version could not use it and so would not pay for itself. Measured, `ConnectivityLazy` is
   *     FASTER on the sparse fixture and 4% slower on the dense one — nothing against the above.
   *     That note was not merely unmeasured; it was weighing the wrong thing.
   *   - '''What is left is the tie-break.''' The guard below keeps the '''existing''' edge when
   *     two costs are equal, so on tied weights the winner is the first vertex in `vertices` order
   *     to offer one, and a parallel fold visits them in some other order. That matters only
   *     because `mst` is documented invariant — and on tied weights the MST is genuinely not
   *     unique, so the guarantee records an accident of this implementation rather than a property
   *     of the problem. Note that no `Random` reaches this algorithm at all: `edgesFrom` reads
   *     `vv.adjacencies` directly rather than through the shuffled `adjacentVertices`, so the
   *     determinism is incidental, not pinned. Relaxing the guarantee is one option, in a release
   *     that can carry a behavioural change; keeping it needs a total order on '''edges''' rather
   *     than on weights, so ties break the same way whatever the grouping.
   *
   * Any parallel measurement must be taken against the '''hoisted''' baseline below, or it will
   * take credit for a sequential win.
   *
   * @param graph    the undirected weighted graph.
   * @param vertices all vertex keys.
   * @param wc       current connectivity state.
   * @return a map from component root to the cheapest crossing edge out of that component.
   */
  private def cheapestCrossingEdges[V, E: Ordering](
                                                           graph: UndirectedGraph[V, E],
                                                           vertices: Seq[V],
                                                           wc: Connectivity[V]
                                                   ): Map[V, Edge[V, E]] =
    // One lookup per vertex, for the whole round. See the note above: this is what #192 changed,
    // and it is why the fold below reads a map rather than calling the union-find per edge end.
    val root: Map[V, V] = vertices.iterator.map(v => v -> wc.getDisjointSet(v)).toMap
    vertices.foldLeft(Map.empty[V, Edge[V, E]]) { (acc, v) =>
      val vRoot: V = root(v)
      val crossingEdges = edgesFrom(graph)(v).filter(e => root(e.other(v)) != vRoot)
      if crossingEdges.isEmpty then acc
      else
        val minEdge = crossingEdges.minBy(_.attribute)
        acc.get(vRoot) match
          case Some(existing) if summon[Ordering[E]].lteq(existing.attribute, minEdge.attribute) => acc
          case _ => acc + (vRoot -> minEdge)
    }

  /**
   * Returns an iterator over all edges adjacent to vertex `v` in `graph`.
   * Uses `Vertex.adjacencies` directly — no traversal engine involvement.
   */
  private def edgesFrom[V, E](graph: EdgeGraph[V, E])(v: V): Iterator[UndirectedEdge[V, E]] =
    for
      vv <- graph.vertexMap.get(v).iterator
      a <- vv.adjacencies.iterator
      e <- a.maybeEdge[E]
      ue <- e match {
        case ee: UndirectedEdge[V, E] @unchecked => Some(ee);
        case _ => None
      }
    yield ue
