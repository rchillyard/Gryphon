package com.phasmidsoftware.gryphon.traverse

import cats.kernel.Monoid
import com.phasmidsoftware.gryphon.core.{AttributedDirectedEdge, Edge, EvaluableGraphNeighboursTraversal, Traversable, TraversalResult, UndirectedEdge, VertexTraversalResult}
// Visitor's own Monoid is hidden so that the wildcard does not make it ambiguous with Cats'.
import com.phasmidsoftware.visitor.core.{*, given}
import scala.annotation.unused
import scala.util.Random

/**
 * A family of graph traversal algorithms unified under a single abstraction.
 *
 * All four classic algorithms — DFS, BFS, Dijkstra, Prim — share the same
 * underlying `Traversal` engine from Visitor. They differ only in:
 *   - the frontier type (Stack, Queue, IndexedPrioQueue)
 *   - the frontier element type (V for DFS/BFS, (E,V) for Dijkstra/Prim)
 *   - the cost-update strategy (none, cumulative, edge-only)
 *
 * ==What this file is, and what the sibling files are (#190)==
 *
 * The `traverse` package looked unbalanced: `ShortestPaths.scala` has `AcyclicShortestPaths.scala`
 * and `BellmanFord.scala` beside it, `MST.scala` has `Kruskal.scala` and `Boruvka.scala`,
 * `StronglyConnectedComponents.scala` has `Kosaraju.scala` — while `ConnectedComponents` and
 * `TopologicalSort` have no second file at all. #190 raised that as surplus files. It is not:
 * the split is the most informative thing in the module, and nothing said it out loud.
 *
 * '''This file holds exactly the algorithms the traversal engine can express''' — those reducible
 * to a frontier, a neighbour rule and a cost rule, so that they fall out of `Traversal` and need
 * no file of their own: `ShortestPaths.dijkstra` and `aStar`, and `MST.prim`.
 *
 * '''The sibling files hold exactly the ones it cannot.''' That is a real category and not noise:
 *
 *  - `Kruskal` — sort the edges, then union-find;
 *  - `Boruvka` — rounds over components;
 *  - `BellmanFord` — V−1 sweeps over the whole edge set;
 *  - `AcyclicShortestPaths` — relaxation in topological order;
 *  - `Kosaraju` — two depth-first passes with bookkeeping in between.
 *
 * All five are `private[traverse]` (#171, 1.15.0), so a caller reaches them only through the
 * problem object — `MST.kruskal`, not `Kruskal.mst` — and the file boundary costs them nothing.
 *
 * So the rule for this package is that `traverse` is where '''algorithms''' live, and the question
 * a reader needs answered is which of them the engine expresses. The result types are shapes
 * rather than algorithms, so they left for `core` in 1.16.0 — which is why `TraversalResult`
 * moved under #190 and this file deliberately did not.
 *
 * @tparam V the vertex type
 * @tparam E the edge-attribute type (Unit for DFS/BFS)
 * @tparam R the result type recorded per vertex
 */
trait GraphTraversal[V, E, R]:

  /**
   * Runs the traversal from `start` on `graph`, returning a `TraversalResult`.
   *
   * @param graph  the graph to traverse.
   * @param start  the starting vertex.
   * @param random controls adjacency ordering.
   * @return a `TraversalResult[V, R]` mapping each visited vertex to its result.
   */
  def run(graph: Traversable[V])(start: V)(using random: Random = Random()): TraversalResult[V, R]

// ============================================================
// UnweightedTraversal — shared base for DFS and BFS
// ============================================================

/**
 * The visitor used by the unweighted traversals: each visited vertex is journaled
 * together with the value it evaluates to. Named because it appears in the signature
 * of `UnweightedTraversal.search`, which subclasses implement.
 *
 * @tparam V the vertex type.
 * @tparam T the type each visited vertex is mapped to.
 */
type UnweightedVisitor[V, T] = Visitor[V, Mapped[V, T], QueueJournal[(V, Option[T])]]

/**
 * Abstract base class for the unweighted traversals, DFS and BFS.
 *
 * Mirrors [[WeightedTraversal]] for the `E = Unit` half of the family: the
 * `EvaluableGraphNeighboursTraversal` wiring, the journaled visitor and the unwrapping
 * of the result all live here, and a subclass supplies only the engine entry point.
 * DFS and BFS then differ in exactly one expression.
 *
 * This is the single implementation of a mapped unweighted traversal.
 * `Traversable.vertexMappedTraversalDfs` and `vertexMappedTraversalBfs` delegate to it; until
 * 1.11.0 they carried a copy of this body, so Gryphon had two parallel APIs for one operation,
 * one of which had no callers at all and the other only tests. `fulfill` is what the two had
 * that this class lacked, so it moves here rather than the duplication staying.
 *
 * NOTE that the frontier is not named here, unlike in `WeightedTraversal` where the
 * `IndexedPrioQueue` is a `given`. The stack and the queue live inside Visitor's
 * `Traversal.dfs` and `Traversal.bfs`, so for these two the frontier is a consequence
 * of which engine the subclass names rather than something this class can vary.
 *
 * @tparam V the vertex type.
 * @tparam T the type each visited vertex is mapped to.
 * @param fulfill the transformation applied to each visited vertex; `identity` for a
 *                traversal that simply reports the vertices it reached.
 */
abstract class UnweightedTraversal[V, T](fulfill: V => T) extends GraphTraversal[V, Unit, T]:

  /**
   * Runs Visitor's traversal engine from `start`, with the frontier that engine implies.
   *
   * DFS: `Traversal.dfs` — a stack, so the deepest frontier element is expanded next.
   * BFS: `Traversal.bfs` — a queue, so the earliest-discovered element is expanded next.
   *
   * `GraphNeighbours` is supplied by the enclosing `GraphNeighboursTraversal`, which is
   * what carries the caller's `Random` into adjacency ordering; taking it as a context
   * parameter here is what keeps that single source of neighbours for both subclasses.
   *
   * @param start   the starting vertex.
   * @param visitor the journaled visitor to record into.
   * @return the visitor, after the traversal has run.
   */
  protected def search(start: V, visitor: UnweightedVisitor[V, T])(using GraphNeighbours[V]): UnweightedVisitor[V, T]

  def run(graph: Traversable[V])(start: V)(using random: Random = Random()): TraversalResult[V, T] =
    new EvaluableGraphNeighboursTraversal[V, T, TraversalResult[V, T]](fulfill)(graph) {
      def traversal: TraversalResult[V, T] =
        val visitor = JournaledVisitor.withQueueJournal[V, T]
        val result = search(start, visitor)
        VertexTraversalResult(
          result.result.iterator.collect { case (v, Some(r)) => v -> r }.toMap
        )
    }.traversal

// ============================================================
// DFS
// ============================================================

/**
 * Depth-first search traversal, mapping each visited vertex through `fulfill`.
 *
 * `DFSTraversal[V]()` is the identity case, where each visited vertex maps to itself.
 *
 * @tparam V the vertex type.
 * @tparam T the type each visited vertex is mapped to.
 * @param fulfill the transformation applied to each visited vertex.
 */
case class DFSTraversal[V, T](fulfill: V => T) extends UnweightedTraversal[V, T](fulfill):

  protected def search(start: V, visitor: UnweightedVisitor[V, T])(using GraphNeighbours[V]): UnweightedVisitor[V, T] =
    Traversal.dfs(start, visitor)

object DFSTraversal:
  /**
   * The identity traversal: each visited vertex maps to itself.
   */
  def apply[V](): DFSTraversal[V, V] = DFSTraversal(identity)

// ============================================================
// BFS
// ============================================================

/**
 * Breadth-first search traversal, mapping each visited vertex through `fulfill`.
 *
 * `BFSTraversal[V]()` is the identity case, where each visited vertex maps to itself.
 *
 * @tparam V the vertex type.
 * @tparam T the type each visited vertex is mapped to.
 * @param fulfill the transformation applied to each visited vertex.
 */
case class BFSTraversal[V, T](fulfill: V => T) extends UnweightedTraversal[V, T](fulfill):

  protected def search(start: V, visitor: UnweightedVisitor[V, T])(using GraphNeighbours[V]): UnweightedVisitor[V, T] =
    Traversal.bfs(start, visitor)

object BFSTraversal:
  /**
   * The identity traversal: each visited vertex maps to itself.
   */
  def apply[V](): BFSTraversal[V, V] = BFSTraversal(identity)

// ============================================================
// WeightedTraversal — shared base for Dijkstra and Prim
// ============================================================

/**
 * Abstract base class for the weighted graph traversals: Dijkstra, A* and Prim.
 *
 * Encapsulates their shared structure: an `IndexedPrioQueue` frontier of `(cost, node)` elements
 * with one entry per node, a bookkeeping `CostUpdate`, and a [[CheapestEdges]] table of cost and
 * predecessor edge per node, written only by `CostUpdate`.
 *
 * ==Nodes, and the two ways to run (#235)==
 *
 * The traversal is written once, over a node type that [[FrontierNodes]] supplies:
 *
 *  - [[run]] numbers the graph's vertices, using the `VertexIndex` its `VertexMap` builds once,
 *    and traverses the numbers. The queue's index, the visited set and `CheapestEdges` are then
 *    arrays, and the adjacencies come from compressed arrays, so no vertex is hashed during the
 *    traversal. Every `ShortestPaths` method and `MST.prim` use this.
 *  - [[runDirect]] traverses the vertices themselves, keyed by hash, as every weighted traversal
 *    did until #235. It is slower, and every step is in terms of the graph's own vertices, which
 *    makes it the clearer one to read. It is also the reference the numbered form is tested
 *    against.
 *
 * Both report in vertices, and both give the same costs. For a fixed seed they may record
 * different edges among several of equal cost, because they draw adjacencies in different orders.
 *
 * The context bound is `E: {Monoid, Ordering}` — all three need a seed cost (`Monoid.empty`) and
 * a cost ordering. Dijkstra and A* also use `Monoid.combine` to accumulate path cost; Prim never
 * does.
 *
 * Concrete subclasses differ in:
 *   - `edgeCost` — how the frontier cost is computed from an edge:
 *     cumulative (`Monoid.combine`) for Dijkstra and A*; edge weight only for Prim.
 *   - `filterEdge` — which edges are admitted and what concrete `R` type they have:
 *     only `AttributedDirectedEdge` for Dijkstra and A*; all edges for Prim.
 *   - `priority` and `isGoal`, which only A* and the goal-directed Dijkstra override.
 *
 * Until #235 a subclass also said how to find an edge's destination, `e.black` or `e.other(v)`.
 * It no longer needs to: the destination is the adjacency's far end, which `Adjacency.vertex`
 * already gives, flipped for an undirected edge, and which the index numbers once per graph.
 *
 * NOTE on lazy evaluation: `en._1` and `en._2` must be extracted via strict `val`
 * with explicit type ascriptions inside the expansion that `Neighbours` and
 * `CostUpdate` share (#231). Using tuple pattern matching
 * `val (accCost, n) = en` can generate a lazy binding that captures incorrectly
 * when the resulting `Iterator` is consumed lazily, causing `edgeCost` to receive
 * `zero` instead of the actual accumulated cost (a Heisenbug).
 *
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have Monoid and Ordering.
 * @tparam R the result type; must be a subtype of Edge[V, E].
 */
abstract class WeightedTraversal[V, E: {Monoid, Ordering}, R <: Edge[V, E]]
        extends GraphTraversal[V, E, R]:

  /**
   * Computes the frontier cost for a neighbour reachable via `e` from a vertex `v`
   * settled at `accCost`.
   *
   * Dijkstra: `Monoid[E].combine(accCost, e.attribute)` — cumulative path cost.
   * Prim:     `e.attribute`                              — edge weight only.
   */
  protected def edgeCost(accCost: E, e: Edge[V, E], v: V): E

  /**
   * Admits an edge and casts it to the concrete result type `R`, or rejects it.
   *
   * Dijkstra: admits only `AttributedDirectedEdge` instances.
   * Prim:     admits all edges.
   */
  protected def filterEdge(e: Edge[V, E]): Option[R]

  /**
   * The priority, on the frontier, of a vertex `v` known at cost `g`.
   *
   * Dijkstra and Prim order the frontier by cost alone, which is this default. A* overrides it
   * with `g + h(v)`, while the frontier element still carries the true `g` -- that, and the goal
   * below, are the whole difference between A* and Dijkstra, which is why they are seams here
   * rather than literals in `run`.
   *
   * An override must agree with `Ordering[E]` about which of two costs for the SAME vertex is
   * better, because `CostUpdate` records an improvement, by `Ordering[E]`, for the same offer the
   * queue lowers its entry for, by this priority. A* satisfies that: `h(v)` is constant for a
   * given `v`, so a decrease in `g` is a decrease in `g + h(v)`.
   *
   * Until #235 this seam was `frontierOrdering`, an `Ordering[(E, V)]`. A priority of a cost and a
   * vertex serves both forms of [[run]] without building a pair per comparison.
   */
  protected def priority(g: E, @unused v: V): E = g

  /**
   * The far end of edge `e`, viewed from vertex `v`.
   *
   * No longer used: since #235 the far end comes from the adjacency, which already knows it.
   * Kept, and given a default, only so that 1.17.x stays binary compatible.
   */
  @deprecated("unused since #235: the far end comes from the adjacency", "1.17.5")
  protected def destination(v: V, e: Edge[V, E]): V = e match
    case ue: UndirectedEdge[V, E] => ue.other(v)
    case de => de.black

  /**
   * The frontier ordering of a (cost, vertex) pair.
   *
   * No longer used: since #235 the frontier is ordered by [[priority]], and overriding this
   * has no effect. Kept only so that 1.17.x stays binary compatible.
   */
  @deprecated("unused since #235: override priority instead", "1.17.5")
  protected def frontierOrdering: Ordering[(E, V)] = Ordering.by(_._1)

  /**
   * Whether settling `v` ends the traversal.
   *
   * The engine tests this AFTER dequeue and visit, not at discovery, which is what makes it a
   * sound stopping rule: a vertex is settled at its final cost, so stopping there still reports
   * an optimal path to it. Stopping at discovery would not.
   *
   * The default never stops early, so Dijkstra and Prim cover everything reachable.
   */
  protected def isGoal(v: V): Boolean = false

  /**
   * Runs the traversal from `start` on `graph`, over the graph's numbered vertices (#235).
   *
   * A `graph` without a vertex index, which can only be a `Traversable` implemented outside this
   * library, is traversed directly, as by [[runDirect]].
   *
   * @param graph  the graph to traverse.
   * @param start  the starting vertex.
   * @param random controls adjacency ordering.
   * @return a `TraversalResult[V, R]` mapping each settled vertex to its result.
   * @throws GraphException if `start` is not a vertex of `graph`.
   */
  def run(graph: Traversable[V])(start: V)(using random: Random = Random()): TraversalResult[V, R] =
    runWith(FrontierNodes.of(graph), start)

  /**
   * Runs the traversal from `start` on `graph`, over the graph's own vertices (#235).
   *
   * This is the traversal as it was before vertices were numbered: the queue's index, the visited
   * set and the table of cheapest edges are keyed by vertex, and the adjacencies come from
   * `filteredAdjacencies`. It gives the same costs as [[run]], more slowly. Use it to read or
   * step through the algorithm in the graph's own terms, or as a reference to check [[run]]
   * against.
   *
   * @param graph  the graph to traverse.
   * @param start  the starting vertex.
   * @param random controls adjacency ordering.
   * @return a `TraversalResult[V, R]` mapping each settled vertex to its result.
   */
  def runDirect(graph: Traversable[V])(start: V)(using random: Random = Random()): TraversalResult[V, R] =
    runWith(FrontierNodes.direct(graph), start)

  /**
   * The traversal, over whatever nodes `nodes` supplies.
   *
   * @param nodes the frontier's nodes: the vertices, or their numbers.
   * @param start the starting vertex.
   * @tparam N the node type.
   */
  private def runWith[N](nodes: FrontierNodes[V, N], start: V)(using random: Random): TraversalResult[V, R] =
    val zero: E = summon[Monoid[E]].empty
    val first: N = nodes.node(start)

    // cheapest: the cheapest known cost and incoming edge per node (typed as R for cast-free
    // access), with the start known at zero and no edge. Written only by CostUpdate (#233).
    val cheapest: CheapestEdges[N, E, R] = nodes.cheapestEdges[E, R](first, zero)

    // Ordering: by priority, which is the cost alone except for A*'s g + h(v). See priority.
    given Ordering[(E, N)] = Ordering.by((en: (E, N)) => priority(en._1, nodes.vertex(en._2)))

    // Evaluable: when (cost, n) is settled, return its predecessor edge.
    given Evaluable[(E, N), R] with
      def evaluate(en: (E, N)): Option[R] = cheapest.edgeTo(en._2)

    // The one walk of a settled node's adjacencies: each admitted edge with the neighbour's cost
    // and node. Neighbours and CostUpdate both read it, and SettledExpansion sees that it
    // is made once per settled node rather than once for each of them (#231).
    // IMPORTANT: use en._1 / en._2, not pattern matching, to avoid lazy binding bug.
    // The list is strict, which also keeps accCost from being captured by a lazy iterator.
    val expansion: SettledExpansion[(E, N), (E, N, R)] = SettledExpansion { (en: (E, N)) =>
      val accCost: E = en._1
      val v: V = nodes.vertex(en._2)
      nodes.adjacencies(en._2)
              .flatMap(wa => wa._2.maybeEdge[E].flatMap(filterEdge).map(e => (edgeCost(accCost, e, v), wa._1, e)))
              .toList
    }

    // Neighbours: expand (accCost, n) into (newCost, neighbour) pairs. Its only side effect is
    // that expansion remembers the walk for CostUpdate; all bookkeeping is owned by CostUpdate.
    given Neighbours[(E, N), (E, N)] with
      def neighbours(en: (E, N)): Iterator[(E, N)] =
        expansion.expandFor(en).iterator.map(x => (x._1, x._2))

    // CostUpdate: after settling (cost, n), re-check each neighbour, from the expansion Neighbours
    // has just made for the same node (#231), so in the same order the frontier was offered them.
    // Owns all writes to cheapest, whose relax makes the decision:
    //   - w not yet known: first discovery — record its cost and edge.
    //   - w known at oldCost, improved on, and w in frontier — record the new cost and edge.
    //   - otherwise:    no-op.
    // The queue itself needs no help: the engine offers every (newCost, w), and an
    // IndexedPrioQueue keyed by node lowers w's entry when the offer is cheaper (Visitor#62).
    // The contains guard still matters: for Prim, a settled vertex can be offered a cheaper
    // edge, and its predecessor must not change.
    given CostUpdate[(E, N), IndexedPrioQueue] with
      def update(frontier: IndexedPrioQueue[(E, N)], en: (E, N)): IndexedPrioQueue[(E, N)] =
        // The frontier is not changed here, so one membership test serves every neighbour.
        val open: (E, N) => Boolean = (oldCost, w) => frontier.contains((oldCost, w))
        expansion.reuse(en).foreach(x => cheapest.relax(x._2, x._1, x._3)(open))
        frontier

    // A node of the frontier is the node, not the (cost, node) pair: one entry per node, and the
    // visited set bestFirstWeighted builds from this identity agrees with the queue. For numbered
    // nodes the identity is Visitor's dense one, and both are arrays (Visitor#72).
    given NodeIdentity[(E, N)] = nodes.identity[E]
    given IndexedPrioQueue[(E, N)] = IndexedPrioQueue.empty[(E, N)]

    val visitor: Visitor[(E, N), Mapped[(E, N), R], QueueJournal[((E, N), Option[R])]] =
      JournaledVisitor.withQueueJournal[(E, N), R]
    val result = Traversal.bestFirstWeighted((zero, first), visitor, en => isGoal(nodes.vertex(en._2)))

    // Back from nodes to vertices; the start has no predecessor, so collect drops it.
    VertexTraversalResult(
      result.result.iterator.collect { case ((_, n), Some(e)) => nodes.vertex(n) -> e }.toMap
    )

// ============================================================
// Dijkstra
// ============================================================

/**
 * Dijkstra's shortest-path traversal.
 * See [Dijkstra's Algorithm](https://en.wikipedia.org/wiki/Dijkstra%27s_algorithm).
 *
 * Uses cumulative path cost as the frontier priority. Only `AttributedDirectedEdge`
 * instances are admitted — the result type is `TraversalResult[V, AttributedDirectedEdge[V, E]]`,
 * preserving full edge information without casts.
 *
 * Requires `E: {Monoid, Ordering}` — `Monoid` extends `Zero` so the `Zero`
 * requirement of `WeightedTraversal` is automatically satisfied, and `combine`
 * is additionally available for cumulative path cost computation.
 *
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have Monoid and Ordering.
 */
/**
 * The shared half of Dijkstra and A*: cumulative cost over directed attributed edges.
 *
 * All three of `WeightedTraversal`'s abstract members are the same for both, and necessarily so
 * rather than by coincidence -- A* is Dijkstra with the frontier ordered by `g + h(v)` and a
 * stopping condition, so anything true of how Dijkstra reads the graph is true of how A* reads
 * it. A change to `filterEdge` here would have to be made twice if these were written out twice.
 *
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have `Monoid` and `Ordering`.
 */
abstract class CumulativeDirectedTraversal[V, E: {Monoid, Ordering}]
        extends WeightedTraversal[V, E, AttributedDirectedEdge[V, E]]:

  protected def edgeCost(accCost: E, e: Edge[V, E], v: V): E =
    summon[Monoid[E]].combine(accCost, e.attribute)

  @deprecated("unused since #235: the far end comes from the adjacency", "1.17.5")
  override protected def destination(v: V, e: Edge[V, E]): V =
    e.black

  protected def filterEdge(e: Edge[V, E]): Option[AttributedDirectedEdge[V, E]] = e match
    case ade: AttributedDirectedEdge[V, E] => Some(ade)
    case _ => None

case class DijkstraTraversal[V, E: {Monoid, Ordering}]()
        extends CumulativeDirectedTraversal[V, E]

/**
 * Dijkstra's traversal, stopping once a vertex satisfying `goal` is settled (#249).
 *
 * `DijkstraTraversal` settles everything reachable, which is the single-source answer. A caller
 * who wants one route pays for all of them; on a random goal, stopping when it is settled does
 * about half the work. The engine tests the goal after dequeue, so the vertex it stops at has its
 * final cost, the same as `DijkstraTraversal` reports.
 *
 * The goal is a predicate, as it is for `bfs`. Since vertices are settled in order of cost, the
 * vertex it stops at is the '''nearest''' one satisfying `goal`: `_ == target` for one
 * destination, or any test at all for the nearest of several.
 *
 * `AStarTraversal` with a zero heuristic would stop in the same place, but its frontier ordering
 * adds `h(v)` on every comparison, which for a boxed `E` allocates. This keeps Dijkstra's
 * ordering, by cost alone, and changes only the stopping rule.
 *
 * If no reachable vertex satisfies `goal`, nothing stops the traversal early, and the result is
 * the full tree.
 *
 * @param goal the stopping condition, tested on each vertex as it is settled.
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have `Monoid` and `Ordering`.
 */
case class GoalDijkstraTraversal[V, E: {Monoid, Ordering}](goal: V => Boolean)
        extends CumulativeDirectedTraversal[V, E]:

  override protected def isGoal(v: V): Boolean = goal(v)

// ============================================================
// A*
// ============================================================

/**
 * The A* shortest-path traversal: Dijkstra, guided towards `goal` by `heuristic`.
 * See [A* search algorithm](https://en.wikipedia.org/wiki/A*_search_algorithm).
 *
 * Dijkstra settles vertices in order of `g`, the cost from the start. A* settles them in order of
 * `f = g + h(v)`, where `h` estimates the cost remaining to the goal, so the frontier grows
 * towards the goal instead of outwards in all directions. Both return the same optimal path; A*
 * usually reaches it having settled fewer vertices. Measured in `AStarSpec` on a 12x12 grid with
 * an expensive wall: '''62 vertices settled with a Manhattan heuristic against 126 with none''',
 * for the same optimal cost. The comparison there is A* against A*, both stopping at the same
 * goal, because `dijkstra` has no goal and would be beaten by any early stop at all.
 *
 * ==The heuristic must be CONSISTENT, not merely admissible==
 *
 * Admissible means `h` never overestimates. Consistent (monotone) is stronger: for every edge
 * `v -> w`, `h(v) <= cost(v, w) + h(w)`.
 *
 * The engine's `VisitedSet` will not re-open a settled vertex. With a consistent heuristic that
 * is correct, because A* never needs to. With an admissible-but-inconsistent one it does need to,
 * '''and this will quietly return a suboptimal path rather than raise anything'''. Supporting
 * inconsistent heuristics would need a re-openable visited set in Visitor, which is a separate
 * question and not one to meet by surprise.
 *
 * Manhattan distance on a grid whose minimum step cost is 1 is consistent. So is the constant
 * zero, which makes A* exactly Dijkstra -- a useful thing to compare against in a test.
 *
 * @param goal      the vertex to stop at, once it is settled.
 * @param heuristic the estimated remaining cost from a vertex to `goal`; must be consistent.
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have `Monoid` and `Ordering`.
 */
case class AStarTraversal[V, E: {Monoid, Ordering}](goal: V, heuristic: V => E)
        extends CumulativeDirectedTraversal[V, E]:

  // f = g + h(v). The element keeps the true g, which is what CostUpdate relaxes on; only the
  // comparison adds h. Since h(v) is fixed for a given v, the two agree about improvements.
  override protected def priority(g: E, v: V): E =
    summon[Monoid[E]].combine(g, heuristic(v))

  @deprecated("unused since #235: override priority instead", "1.17.5")
  override protected def frontierOrdering: Ordering[(E, V)] =
    Ordering.by((gv: (E, V)) => summon[Monoid[E]].combine(gv._1, heuristic(gv._2)))

  override protected def isGoal(v: V): Boolean = v == goal

// ============================================================
// Prim
// ============================================================

/**
 * Prim's minimum spanning tree traversal.
 * See [Prim's Algorithm](https://en.wikipedia.org/wiki/Prim%27s_algorithm).
 *
 * Uses individual edge weight (not cumulative) as the frontier priority, so the
 * cheapest available edge to any unvisited vertex is always chosen next.
 * All edge types are admitted — the result type is `TraversalResult[V, Edge[V, E]]`.
 *
 * Requires only `E: {Monoid, Ordering}` — Prim never accumulates path costs so
 * `Monoid.combine` is not needed. `Zero.identity` seeds the initial frontier cost
 * for the start vertex, which is immediately replaced by actual edge weights.
 *
 * @tparam V the vertex type.
 * @tparam E the edge-weight type; must have Zero and Ordering.
 */
case class PrimTraversal[V, E: {Monoid, Ordering}]()
        extends WeightedTraversal[V, E, Edge[V, E]]:

  protected def edgeCost(accCost: E, e: Edge[V, E], v: V): E =
    e.attribute

  @deprecated("unused since #235: the far end comes from the adjacency", "1.17.5")
  override protected def destination(v: V, e: Edge[V, E]): V = e match
    case ue: UndirectedEdge[V, E] => ue.other(v)
    case de => de.black

  protected def filterEdge(e: Edge[V, E]): Option[Edge[V, E]] =
    Some(e)
