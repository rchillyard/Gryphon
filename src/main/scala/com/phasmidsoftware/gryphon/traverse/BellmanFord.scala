/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.VertexTraversalResult

import cats.kernel.Monoid
import com.phasmidsoftware.gryphon.adjunct.{AttributedDirectedEdge, DirectedEdge, DirectedGraph}
import com.phasmidsoftware.gryphon.core.{Cycle, GraphException}
import scala.annotation.tailrec
import scala.collection.immutable.Queue
import scala.util.Random

/**
 * Computes shortest paths in a weighted directed graph using the
 * Bellman-Ford-Moore algorithm (queue-based Bellman-Ford).
 *
 * Unlike Dijkstra, this algorithm correctly handles negative edge weights.
 * Unlike `AcyclicShortestPaths`, it works on graphs with cycles.
 * It detects negative cycles reachable from the source and returns `Left(cycle)` in that case,
 * naming the cycle rather than merely reporting that there was one. See #193.
 *
 * Algorithm (Bellman-Ford-Moore):
 *   1. Seed a queue with `start` at distance zero.
 *   2. Dequeue vertex `v`; for each outgoing edge v→w:
 *      if dist(w) > dist(v) + weight, relax and enqueue w (if not already queued).
 *   3. Track enqueue count per vertex — if any vertex is enqueued V times,
 *      a negative cycle is reachable → trace it out of `pred` and return Left.
 *   4. Terminate when queue is empty → return Right(result).
 *
 * Time complexity: O(VE) worst case, much faster in practice due to early termination.
 *
 * The edge-weight type `E` requires `Monoid` (zero + combine) and `Ordering`
 * (comparison) — consistent with `AcyclicShortestPaths`.
 */
// The implementation lives here; the entry point is on the problem object -- see #171.
// Named for the algorithm because that is what it IS, and private because that is not
// how a caller should reach it: `MST.kruskal`, `ShortestPaths.bellmanFord` and the rest
// say which problem is being solved, which is the decision a caller actually makes.
private[traverse] object BellmanFord:

  /**
   * Computes shortest paths from `start` to all reachable vertices in `graph`.
   *
   * ==What the seed does, and what it does not==
   *
   * Not the costs. Relaxation visits every edge, so the distances are correct and identical
   * whatever order the edges come in. What `random` decides is '''which of several equal-cost
   * predecessors is recorded''', and hence which shortest path is reported when more than one is
   * shortest. On a graph with a unique shortest path to every vertex the seed is invisible.
   *
   * That is the same variation Dijkstra and Prim have, and they have always taken a generator;
   * until 1.14.0 this method did not, and `filteredAdjacencies` below fell to its own default —
   * a fresh generator per vertex, unreachable from the call site. See #154, and #141, whose rule
   * said relaxation-based algorithms were immune to adjacency order. They are not.
   *
   * @param graph the directed graph (may contain cycles and negative weights).
   * @param start the source vertex.
   * @param random the generator deciding adjacency order, and hence which of several equal-cost
   *               paths is reported.
   * @tparam V the vertex type.
   * @tparam E the edge-weight type; must have `Monoid` and `Ordering`.
   * @return `Right(VertexTraversalResult)` mapping each reachable non-source vertex
   *         to its shortest-path incoming edge, or `Left(Cycle)` naming a negative cycle
   *         reachable from `start`.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   *       The distances do not vary; which of several equal-cost predecessors is recorded does.
   *       Which negative cycle is named, when there are several, varies too.
   */
  def shortestPaths[V, E: {Monoid, Ordering}](graph: DirectedGraph[V, E], start: V)(using random: Random = Random()): Either[Cycle[V], VertexTraversalResult[V, DirectedEdge[V, E]]] =
    val em = implicitly[Monoid[E]]
    val eo = implicitly[Ordering[E]]
    val vertexCount = graph.order

    /**
     * Everything the queue-based relaxation carries. These five travelled as five mutable
     * collections and a `var`; they are one immutable value now, threaded through the loop.
     *
     * @param dist     best known cost to each reached vertex.
     * @param pred     the edge by which each vertex was last relaxed — the result.
     * @param onQueue  which vertices are already waiting, so they are not queued twice.
     * @param enqueued how many times each vertex has been queued; `vertexCount` proves a cycle.
     * @param queue    the work still to do.
     */
    final case class State(
                                  dist: Map[V, E],
                                  pred: Map[V, DirectedEdge[V, E]],
                                  onQueue: Set[V],
                                  enqueued: Map[V, Int],
                                  queue: Queue[V]
                          )

    /**
     * Names the negative cycle sitting in `pred`, starting the trace at `from`.
     *
     * `pred` has at most one entry per vertex, so following it is a walk with no choices: from
     * any vertex it either runs out at `start`, which has no predecessor, or it enters a cycle
     * and goes round for ever. The first vertex it meets twice is therefore on the cycle, and
     * everything walked since that vertex first appeared '''is''' the cycle.
     *
     * The textbook move here is to step back `vertexCount` times and declare the landing point
     * to be on the cycle. That is not safe in this implementation: `pred` is rewritten as the
     * relaxation proceeds, so the chain in hand at detection time is not the historical walk the
     * counting argument is about, and a fixed number of steps can land on a chain that simply
     * ends. Tracing to the first repeat makes no such assumption.
     *
     * `order` is built newest-first, so the segment from the repeat onwards is already in the
     * direction the edges run: `pred` points backwards, and reading the list forwards undoes it.
     */
    def negativeCycle(pred: Map[V, DirectedEdge[V, E]], from: V): Option[Cycle[V]] =
      @tailrec
      def trace(v: V, seen: Map[V, Int], order: List[V]): Option[Cycle[V]] =
        seen.get(v) match
          case Some(first) => Some(Cycle(order.take(order.size - first)))
          case None => pred.get(v) match
            case Some(edge) => trace(edge.white, seen + (v -> order.size), v :: order)
            case None => None // the chain ran out at the source: no cycle on this walk
      trace(from, Map.empty, Nil)

    /**
     * Relaxes one edge leaving `v`. `Left` means a negative cycle has been proved: a vertex
     * queued `vertexCount` times cannot be explained by any simple path.
     */
    def relax(state: State, v: V, edge: AttributedDirectedEdge[V, E]): Either[Cycle[V], State] =
      val w = edge.black
      val newDist = em.combine(state.dist(v), edge.attribute)
      if !state.dist.get(w).forall(eo.lt(newDist, _)) then Right(state)
      else
        val relaxed = state.copy(dist = state.dist + (w -> newDist), pred = state.pred + (w -> edge))
        if relaxed.onQueue.contains(w) then Right(relaxed)
        else
          val count = relaxed.enqueued.getOrElse(w, 0) + 1
          // `<` is the tight bound: a vertex on a simple path can be enqueued at most
          // `vertexCount - 1` times, so the `vertexCount`-th enqueue proves a negative cycle.
          // Loosening it to `<=` would still prove the cycle, one round later, and return the
          // same `Left` — so that mutation survives permanently and by design. It costs a
          // round of work, not correctness. See issue #83.
          if count < vertexCount then
            Right(relaxed.copy(
              queue = relaxed.queue.enqueue(w),
              onQueue = relaxed.onQueue + w,
              enqueued = relaxed.enqueued + (w -> count)
            ))
          else
            Left(negativeCycle(relaxed.pred, w).getOrElse(
              throw GraphException(s"BellmanFord: a negative cycle through $w was proved but could not be traced; this is a bug")))

    @tailrec
    def loop(state: State): Either[Cycle[V], State] =
      state.queue.dequeueOption match
        case None =>
          Right(state) // nothing left to relax: the distances are final
        case Some((v, rest)) =>
          val popped = state.copy(queue = rest, onQueue = state.onQueue - v)
          val relaxedAll = graph.filteredAdjacencies(_ => true)(v)(using random)
                  .flatMap(_.maybeEdge[E].collect { case e: AttributedDirectedEdge[V, E] => e })
                  .foldLeft[Either[Cycle[V], State]](Right(popped)) {
                    case (left@Left(_), _) => left // a negative cycle is already proved; stop
                    case (Right(acc), edge) => relax(acc, v, edge)
                  }
          relaxedAll match
            case Left(cycle) => Left(cycle)
            case Right(next) => loop(next)

    loop(State(Map(start -> em.empty), Map.empty, Set(start), Map(start -> 1), Queue(start)))
            .map(state => VertexTraversalResult(state.pred))
