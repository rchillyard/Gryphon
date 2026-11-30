package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.{AbstractVertexTraversalResult, TraversalResult}

import com.phasmidsoftware.gryphon.adjunct.DirectedGraph
import com.phasmidsoftware.gryphon.core.{Cycle, GraphException}
import com.phasmidsoftware.visitor.core.{*, given}
import scala.annotation.tailrec
import scala.util.Random

/**
 * Represents a "topological sort" of a directed acyclic graph, mapping each vertex to its
 * position in topological order.
 * NOTE that it would also be possible to get the same effect using the Kosaraju algorithm
 * (see `StronglyConnectedComponents.kosaraju`) especially if you're not sure that the directed
 * graph is in fact acyclic.
 * If you have significant doubt, it may be better to use Kosaraju instead.
 * A DAG will result in a topologically sorted set of SCCs, each of which holds only one vertex.
 *
 * @param map a mapping of vertices of type `V` to their position (Int) in topological order.
 * @tparam V the type representing a vertex in the graph.
 */
case class TopologicalSort[V](map: Map[V, Int]) extends AbstractVertexTraversalResult[V, Int](map):
  /**
   * Creates a new instance with the provided vertex-to-position mapping.
   *
   * @param m the updated mapping.
   * @return a new `TraversalResult[V, Int]`.
   */
  def unit(m: Map[V, Int]): TraversalResult[V, Int] = copy(map = m)

/**
 * Provides functionality for topological sorting of directed graphs using the
 * Visitor 1.8.0 typeclass engine.
 *
 * Post-order DFS is used: a vertex is recorded only after all its descendants
 * have been recorded, naturally yielding reverse topological order.
 */
object TopologicalSort:

  /**
   * Performs a topological sort on the given directed graph.
   *
   * Uses post-order DFS (`DfsOrder.Post`) via `Traversal.dfs` so that each vertex
   * appears in the journal only after all vertices reachable from it. The resulting
   * list is in reverse post-order (i.e. topological order).
   *
   * Returns `Left(cycle)` if the graph is cyclic, naming a cycle that proves it.
   *
   * ==Why `Either` and not `Option`==
   *
   * Until 1.16.0 this returned `Option[Seq[V]]`, and a cyclic graph was `None`. That was a
   * defensible reading — a cycle is not an error, and `DirectedGraph.isCyclic` is still the
   * question most callers are asking — but it threw away the one thing a caller who hits the
   * failure actually wants. `docs/textbook-coverage.md` recorded the gap: `isCyclic` reports
   * '''whether''', not '''which''', where S&W's `DirectedCycle` exposes the cycle. `None` cannot
   * carry it and a left-hand side can, which is the whole of #193. `ShortestPaths.bellmanFord`
   * changed in the same release and for the same reason.
   *
   * The cycle does '''not''' vary with `random`: it comes from `findCycle`, which takes no
   * generator. Only the `Right` side is seed-dependent.
   *
   * ==Which of the many valid orders you get==
   *
   * A DAG generally admits several topological orders, and which one comes back is decided by
   * the order `adjacentVertices` yields each vertex's successors in — so it is decided by
   * `random`. Pin a seed and the order is reproducible; supply none and the default builds a
   * fresh generator, so it varies from call to call.
   *
   * Until 1.14.0 this method took no `Random` at all. The `given GraphNeighbours` below closed
   * over `graph.adjacentVertices(v)` with nothing in scope, so the default applied *inside the
   * closure* — a fresh generator per vertex, not even one per sort — and a caller's
   * `given Random = Random(42)` did no work whatever. That is #131, and it is the reason
   * `AcyclicShortestPaths` could not be pinned either (#154).
   *
   * @param graph the directed graph to sort.
   * @param random the generator deciding the adjacency order, and hence which valid topological
   *               order is returned.
   * @tparam V the vertex attribute type.
   * @tparam E the edge attribute type.
   * @return `Right(Seq[V])` in topological order, or `Left(Cycle[V])` if the graph is cyclic.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   *       Every result is a valid topological order; which one you get is what varies.
   *       The `Left` does not vary.
   */
  def sort[V, E](graph: DirectedGraph[V, E])(using random: Random = Random()): Either[Cycle[V], Seq[V]] =
    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)

    // `(using random)` is explicit rather than left to resolution: the whole of #131 was that this
    // line silently took a default, and an explicit argument cannot regress to one unnoticed.
    given GraphNeighbours[V] = (v: V) => graph.adjacentVertices(v)(using random)

    // Run post-order DFS over all vertices, seeding each unvisited component in turn.
    //
    // Every step here is proportional to what the DFS just reached, not to the size of the graph.
    // Until 1.9.0 each iteration did four separate O(V) things — `allVertices.diff(visited)`,
    // rebuilding the VisitedSet by folding markVisited over the whole of `visited`, mapping over
    // the *entire accumulated* journal, and `visited ++` that — so the loop was O(components × V).
    // On a 1491-vertex DAG that was ~123ms, and it dominated AcyclicShortestPaths completely,
    // making the DAG algorithm some 110 times slower than Bellman-Ford on the same graph. Fixing
    // one of the four changes nothing measurable; they have to go together.
    type J = ListJournal[(V, Option[V])]
    val allVertices = graph.vertexMap.keySet.toList

    @tailrec
    def loop(vis: Visitor[V, Mapped[V, V], J], visited: Set[V], vs: VisitedSet[V], candidates: List[V]): Visitor[V, Mapped[V, V], J] =
      candidates match
        case Nil =>
          vis
        case next :: rest if visited.contains(next) =>
          loop(vis, visited, vs, rest) // already reached by an earlier component
        case next :: rest =>
          val result = Traversal.dfs(next, vis, DfsOrder.Post)(using summon[GraphNeighbours[V]], vs, summon[Tracer[V]])
          // ListJournal prepends, so this DFS's vertices are exactly the prefix of the journal that
          // is not yet in `visited`. Taking them costs the size of the component, not of the graph.
          // `.iterator` matters: `result.result.map(...)` is strict, so mapping before taking
          // walks the whole accumulated journal and puts the O(V) term straight back.
          val reached = result.result.iterator.map(_._1).takeWhile(v => !visited.contains(v)).toList
          val nowVisited = visited ++ reached + next
          loop(result, nowVisited, reached.foldLeft(vs)(_.markVisited(_)).markVisited(next), rest)

    val finalVisitor = loop(JournaledVisitor.withListJournal[V, V], Set.empty, summon[VisitedSet[V]], allVertices)
    // ListJournal prepends, so head = last recorded = root in post-order = topological order
    val orderedVertices: List[V] = finalVisitor.result.map(_._1).toList
    // `acyclic` stays the decision, because it is the cheap one: an O(E) scan over a position map
    // the traversal has already paid for. `findCycle` is an independent O(V + E) search and only
    // runs when there is a cycle to name, so the successful path costs exactly what it did before.
    if acyclic(graph, orderedVertices) then Right(orderedVertices)
    else
      // Two exact detectors. `acyclic` is exact because an edge violating reverse post-order is a
      // DFS back edge and nothing else; `findCycle` is exact because a colour DFS finds a cycle
      // in any cyclic digraph. They cannot disagree, so this throw is unreachable -- and it is a
      // throw rather than a fabricated `Cycle` because inventing a cycle the graph does not
      // contain would be worse than failing loudly.
      Left(findCycle(graph).getOrElse(
        throw GraphException(s"TopologicalSort.sort: the order check rejected the result but no cycle could be found; this is a bug")))

  /**
   * Computes a `TopologicalSort` mapping from the given directed graph, or returns
   * `Left(cycle)` if the graph is cyclic.
   *
   * @param graph the directed graph to sort.
   * @param random the generator deciding the adjacency order; see `sort`.
   * @tparam V the vertex attribute type.
   * @tparam E the edge attribute type.
   * @return `Right(TopologicalSort[V])` with each vertex mapped to its position,
   *         or `Left(Cycle[V])` if the graph is cyclic.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def traversal[V, E](graph: DirectedGraph[V, E])(using random: Random = Random()): Either[Cycle[V], TopologicalSort[V]] =
    sort(graph)(using random).map { topologicalOrder =>
      val vertexOrder: Seq[(V, Int)] = topologicalOrder.zipWithIndex.map((v, i) => v -> i)
      TopologicalSort(vertexOrder.toMap)
    }

  /**
   * Finds a cycle in a directed graph, if it has one.
   *
   * This is S&W's `DirectedCycle`, which `docs/textbook-coverage.md` recorded as missing: until
   * 1.16.0 the library could say that a graph was cyclic but not which cycle made it so. It is
   * what fills the `Left` of `sort`, and it is public because "show me the cycle" is a question
   * worth asking on its own — a caller who already knows the graph is cyclic should not have to
   * run a topological sort to find out where.
   *
   * ==A colour DFS, not an inference from the sort==
   *
   * A violating edge in `acyclic` is necessarily a back edge, so the cycle could be recovered by
   * searching from its head back to its tail. This does the plain thing instead: a white/grey/
   * black DFS, which finds a cycle in any cyclic digraph without depending on any reasoning about
   * the order `sort` produced. Being independent of `sort` is the point — it is also what makes
   * the `getOrElse` in `sort` a genuine cross-check rather than a restatement.
   *
   * The walk carries its own stack rather than recursing: the benchmark graphs run to tens of
   * thousands of vertices, and a path-shaped graph would recurse once per vertex.
   *
   * ==No generator, so no variation==
   *
   * Successors come from `graph.edges` rather than from `adjacentVertices`, which is shuffled.
   * So this takes no `Random`, and the cycle it reports is fixed for a given graph. That matters
   * for `DirectedGraph.cycle`, which can therefore be a `lazy val` without acquiring the problem
   * #131 found in `topologicalOrder`.
   *
   * Which cycle you get, when there are several, is still arbitrary — it is whichever the walk
   * closes first. It is a witness, not a canonical answer, and it has no canonical starting
   * vertex either: see `Cycle.sameCycleAs`.
   *
   * @param graph the directed graph to search.
   * @tparam V the vertex attribute type.
   * @tparam E the edge attribute type.
   * @return `Some(Cycle[V])` naming a cycle, or `None` if the graph is acyclic.
   * @note Result: invariant.
   */
  def findCycle[V, E](graph: DirectedGraph[V, E]): Option[Cycle[V]] =
    val successors: Map[V, Seq[V]] = graph.edges.toSeq.groupMap(_.white)(_.black)

    // 1 is grey (on the current path), 2 is black (finished). Absent is white.
    val Grey = 1
    val Black = 2

    /**
     * Rebuilds the cycle closed by the back edge `from -> to`, by walking parent links from
     * `from` up to `to`. For a self-loop the two are the same vertex and the walk is one long.
     */
    def closeCycle(to: V, from: V, parent: Map[V, V]): Cycle[V] =
      @tailrec
      def up(v: V, acc: List[V]): List[V] =
        if v == to then to :: acc
        else parent.get(v) match
          case Some(p) => up(p, v :: acc)
          case None => v :: acc // unreachable: everything grey has a parent, bar the root
      Cycle(up(from, Nil))

    // The stack holds `Right((v, parent))` for "visit v" and `Left(v)` for "v is finished". The
    // finish marker is what a recursive DFS would do on the way out of a call, and it is why the
    // grey set is exactly the current path rather than everything seen so far.
    // Returns the cycle if it finds one, and otherwise the colours it leaves behind: the colours
    // have to come back out so that the next root carries on where this one stopped. Starting
    // each root from an empty map would re-explore the whole graph per component, which is the
    // O(components x V) shape #118 found in `sort` and had to take out again.
    @tailrec
    def loop(stack: List[Either[V, (V, Option[V])]], colour: Map[V, Int], parent: Map[V, V]): Either[Cycle[V], Map[V, Int]] =
      stack match
        case Nil =>
          Right(colour)
        case Left(v) :: rest =>
          loop(rest, colour + (v -> Black), parent)
        case Right((v, _)) :: rest if colour.contains(v) =>
          // Reached again by another edge since it was pushed, and already dealt with.
          loop(rest, colour, parent)
        case Right((v, maybeParent)) :: rest =>
          val parent1 = maybeParent.fold(parent)(p => parent + (v -> p))
          val succs = successors.getOrElse(v, Nil)
          // The grey test has to happen here, when v's edges are examined, and against the grey
          // set as it stands now: grey means "an ancestor of v on this path", which is exactly
          // what a back edge points at. A self-loop is caught by this too, v being grey itself.
          val colour1 = colour + (v -> Grey)
          succs.find(w => colour1.get(w).contains(Grey)) match
            case Some(w) =>
              Left(closeCycle(w, v, parent1))
            case None =>
              val unseen = succs.filterNot(colour1.contains)
              loop(unseen.map(w => Right((w, Some(v)))).toList ++ (Left(v) :: rest), colour1, parent1)

    // One rooted search per still-white vertex, as `sort` does: a cycle need not be reachable
    // from whichever vertex happens to come first. `parent` starts empty each time because a back
    // edge always points at a grey vertex, which is on the current root's path by definition.
    @tailrec
    def roots(vs: List[V], colour: Map[V, Int]): Option[Cycle[V]] =
      vs match
        case Nil => None
        case v :: rest if colour.contains(v) => roots(rest, colour)
        case v :: rest =>
          loop(List(Right((v, None))), colour, Map.empty) match
            case Left(cycle) => Some(cycle)
            case Right(colour1) => roots(rest, colour1)

    roots(graph.vertexMap.keySet.toList, Map.empty)

  /**
   * Determines whether a directed graph is acyclic given a proposed topological order.
   *
   * For every directed edge (white → black), white must appear *strictly before* black
   * in the topological order. If this holds for all edges the graph is acyclic.
   *
   * The comparison has to be strict. `topologicalSort` is a DFS journal filtered by a
   * visited set, so no vertex appears twice and distinct vertices always have distinct
   * positions: for an edge between two different vertices `<` and `<=` agree. They differ
   * on exactly one input, a self-loop `v -> v`, where `<=` is trivially satisfied and the
   * graph is wrongly reported acyclic. A self-loop is a cycle, so `sort` must return `None`.
   *
   * Gryphon does not intend to admit self-loops at all, and the right place to forbid one
   * is at construction — see issue #86, which proposes a constraint-based graph hierarchy
   * with exactly that constraint, tested through `addEdge`. Until that lands this check is
   * the only thing standing between a self-loop and a "topological order" for a graph that
   * has none, so it is kept strict as defence in depth rather than left to the caller.
   *
   * @param graph           the directed graph to check.
   * @param topologicalSort the proposed vertex ordering.
   * @return `true` if acyclic, `false` if cyclic.
   */
  private def acyclic[V, E](graph: DirectedGraph[V, E], topologicalSort: List[V]): Boolean =
    // Positions are indexed once, not searched per edge. `List.indexOf` is O(V), and this called
    // it twice for every edge, which made the check O(V·E) — on a 1491-vertex, 6000-edge DAG that
    // was some 18 million list steps, and it dwarfed the traversal it was checking. The companion
    // `traversal` method already built exactly this map; only `acyclic` did it the slow way.
    val position: Map[V, Int] = topologicalSort.iterator.zipWithIndex.toMap
    graph.edges.forall(edge => position(edge.white) < position(edge.black))
