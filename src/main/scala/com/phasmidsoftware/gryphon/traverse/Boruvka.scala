/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse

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
 * parallelised. Whether it should be is open and '''unmeasured''' — see the note on
 * `cheapestCrossingEdges` for what a parallel version would have to give up, and #75 for the
 * measurement that would decide it.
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
   * ==What a parallel version would have to give up (#75, open and unmeasured)==
   *
   * Replacing the `foldLeft` below with a parallel fold over the vertices is the obvious move. It
   * has never been timed, so nothing here says whether it is worth doing — only what it would
   * cost, so that a measurement can be weighed against something:
   *
   *   1. '''`ConnectivityOptimized` goes.''' Path compression mutates on read, so a parallel
   *      version has to run `ConnectivityLazy`. This is the original objection and the only one
   *      that is forced: the other two below are consequences of a promise we chose to make.
   *   2. '''The tie-break changes.''' The guard below keeps the '''existing''' edge when two costs
   *      are equal, so on tied weights the winner is the first vertex in `vertices` order to offer
   *      one — and `vertices` is `keySet.toSeq`, stable per graph instance and reached by no
   *      `Random`. A parallel fold visits them in some other order and selects a different tied
   *      edge.
   *   3. ...which matters '''only because `mst` is documented invariant''' and measured on fully
   *      tied weights. On tied weights the MST is genuinely not unique, so that guarantee records
   *      an accident of the implementation rather than a property of the problem. If the speed-up
   *      were real it would be reasonable to relax the note instead, in a release that can carry
   *      a behavioural change. Keeping determinism '''and''' going parallel is also possible, but
   *      needs a total order on '''edges''' rather than on weights, so that ties break the same
   *      way whatever the grouping — a new context bound on a public method.
   *
   * So the question is genuinely empirical, and the bound to beat is Amdahl's: whatever fraction
   * of a run this scan actually occupies caps the gain, before `ConnectivityLazy` gives some of it
   * back. `scala-parallel-collections` is not a dependency of this build, and a library has to
   * justify one by the standard applied to `cats-kernel` — but a `Future`-based fold over chunks
   * needs nothing new, so the dependency is not a reason to skip the measurement.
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
    vertices.foldLeft(Map.empty[V, Edge[V, E]]) { (acc, v) =>
      val vRoot: V = wc.getDisjointSet(v)
      val crossingEdges = edgesFrom(graph)(v).filter(e => wc.getDisjointSet(e.other(v)) != vRoot)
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