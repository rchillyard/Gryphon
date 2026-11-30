/*
 * Copyright (c) 2023. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

// Connexions and TraversalResult are no longer imported: they live in this package since 1.16.0
// (#190). The two Traversal classes are algorithms and stay in `traverse`.
import com.phasmidsoftware.gryphon.traverse.{BFSTraversal, DFSTraversal}
import com.phasmidsoftware.visitor.core.*
import scala.collection.mutable
import scala.util.{Random, Try}

/**
 * Trait to define the behavior of a graph-like structure which can be traversed by dfs, dfsAll, and bfs.
 *
 * The traversal engine is provided by Visitor 1.8.0. The mutable `discovered` flag pattern
 * has been replaced by the immutable `VisitedSet[V]` typeclass. Callers continue to pass a
 * `Visitor` in and receive an updated `Visitor` back; the new typeclass machinery is an
 * implementation detail.
 *
 * @tparam V the underlying key (attribute) type for a vertex.
 */
trait Traversable[V] {

  /**
   * The *order* of the graph: the number of vertices.
   *
   * @return the number of vertices in the graph.
   * @note Result: invariant.
   */
  def order: Int

  // `N`, a deprecated alias for `order` since 1.9.0, was removed in 1.14.0 (#160). `order` is the
  // standard graph-theory term and is what the Java facade has always called it; a single capital
  // letter also reads as a type parameter in Scala, which `N` was not.

  /**
   * Retrieves the vertex associated with the given key.
   *
   * @param key the key of type V for which the associated vertex is to be retrieved.
   * @return an Option containing the associated Vertex if found, or None if not.
   * @note Result: invariant.
   */
  def get(key: V): Option[Vertex[V]]

  /**
   * Retrieves the adjacent vertices connected to the specified vertex.
   *
   * This reads each adjacency's own `vertex`, which is the end away from `v`. That matters on
   * undirected graphs: a two-way triplet stores a second, `flipped` adjacency at the far end, and
   * `AdjacencyEdge.vertex` answers `white` rather than `black` for it. Reading `black` off the
   * edge instead would therefore give `v` itself for half the adjacencies of an undirected graph.
   * `Graph.undiscoveredVertices` did exactly that and hid the error behind a filter that admitted
   * only `AttributedDirectedEdge` — the one kind never stored flipped, since `DirectedGraph`
   * passes `bothWays = _ => false` — so it returned `Nil` on undirected graphs rather than wrong
   * answers. It was deleted in 1.12.0 in favour of this method; see issue #106.
   *
   * @param v      the vertex whose adjacent vertices are to be returned.
   * @param random controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @return an iterator over the vertices adjacent to the specified vertex.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def adjacentVertices(v: V)(using random: Random = Random()): Iterator[V]

  /**
   * Filters the adjacent vertices of a given vertex based on a specified predicate.
   *
   * @param predicate a function that evaluates each adjacent vertex and returns true
   *                  if the vertex satisfies the specified condition.
   *
   * @param v         the vertex whose adjacent vertices are to be filtered.
   * @param random    the generator determining the order of the adjacencies, exactly as for the
   *                  sibling `filteredAdjacencies`. Until 1.14.0 this method took no `Random`, so
   *                  `adjacentVertices` fell to its own default and built a fresh unseeded
   *                  generator: a caller's `given Random` stopped at the call site and the order
   *                  could not be pinned. See #153.
   * @return an iterator over the vertices that are adjacent to v and satisfy the predicate.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def filteredAdjacentVertices(predicate: V => Boolean)(v: V)(using random: Random = Random()): Iterator[V] =
    adjacentVertices(v)(using random).filter(predicate)

  /**
   * Filters the adjacencies of a given vertex based on a specified predicate.
   *
   * @param predicate a function that evaluates each `Adjacency[V]`
   *                  and returns true if the adjacency satisfies the specified condition.
   * @param v         the vertex whose adjacencies are to be filtered.
   * @param random    the generator determining the order of the adjacencies. A caller with a
   *                  `given Random` in scope supplies it and gets a reproducible order; the
   *                  default is only reached when nobody has one (#67).
   *
   * @return an iterator over the adjacencies of the given vertex that satisfy the predicate.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def filteredAdjacencies(predicate: Adjacency[V] => Boolean)(v: V)(using random: Random = Random()): Iterator[Adjacency[V]]

  /**
   * Performs a depth-first search (DFS) traversal starting from the specified vertex.
   *
   * Internally uses `Traversal.dfs` from Visitor 1.8.0.  A `given GraphNeighbours[V]`
   * is derived from `adjacentVertices`. No `Evaluable` is needed: since Visitor 1.8.0 a
   * visitor carries whatever it needs to turn a node into a journal entry.
   *
   * @param visitor the visitor, accumulating results into its journal.
   * @param order   whether a vertex is recorded before or after its descendants; pre-order by default.
   * @param v       the starting vertex.
   * @param random  controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @tparam E the journal's element type.
   * @tparam J the journal type.
   * @return the updated visitor after traversal.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def dfs[E, J <: Appendable[E, J]](visitor: Visitor[V, E, J], order: DfsOrder = DfsOrder.Pre)(v: V)(using random: Random = Random()): Visitor[V, E, J]

  /**
   * Performs a DFS traversal for all vertices in the graph using the supplied visitor.
   * Vertices not reachable from the first traversal are visited in subsequent passes.
   *
   * @param visitor the visitor, accumulating results into its journal.
   * @param random  controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @tparam E the journal's element type.
   * @tparam J the journal type.
   * @return the updated visitor after traversing all vertices.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def dfsAll[E, J <: Appendable[E, J]](visitor: Visitor[V, E, J])(using random: Random = Random()): Visitor[V, E, J]

  // NOTE: `dfsFrom`, the multi-source counterpart of `dfsAll` (#113), is deliberately NOT declared
  // here, although this is where it belongs beside `dfs`, `dfsAll` and `bfs`. A new ABSTRACT member
  // on a published trait is a ReversedMissingMethodProblem: any implementation of `Traversable`
  // outside this library would stop linking. MiMa caught exactly that. It lives on `VertexMap` and
  // `Graph` instead, which costs only a caller working against `Traversable` abstractly, and keeps
  // this a patch release rather than forcing a major one. Move it here at the next major bump.

  /**
   * Performs a breadth-first search (BFS) traversal starting from the specified vertex.
   *
   * @param visitor the visitor, accumulating results into its journal.
   * @param v       the starting vertex.
   * @param goal    an optional early-termination predicate; traversal halts after recording
   *                the first node for which `goal` returns true.
   *
   * @param random  controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @tparam E the journal's element type.
   * @tparam J the journal type.
   * @return the updated visitor after traversal.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def bfs[E, J <: Appendable[E, J]](visitor: Visitor[V, E, J])(v: V, goal: V => Boolean = _ => false)(using random: Random = Random()): Visitor[V, E, J]


  /**
   * Performs a DFS traversal applying `fulfill` to each visited vertex and returns a
   * `VertexTraversalResult` mapping each vertex to its result.
   *
   * @param fulfill transformation function applied to each vertex.
   * @param start   the starting vertex.
   * @param random  controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @tparam T the result type produced by `fulfill`.
   * @return `Try[TraversalResult[V, T]]` containing the traversal result or a failure.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def vertexMappedTraversalDfs[T](fulfill: V => T)(start: V)(using random: Random = Random()): Try[TraversalResult[V, T]] =
    Try(DFSTraversal(fulfill).run(this)(start))

  /**
   * Performs a BFS traversal applying `fulfill` to each visited vertex and returns a
   * `VertexTraversalResult` mapping each vertex to its result.
   *
   * @param fulfill transformation function applied to each vertex.
   * @param start   the starting vertex.
   * @param random  controls adjacency ordering (implicit); see `filteredAdjacencies`.
   * @tparam T the result type produced by `fulfill`.
   * @return `Try[TraversalResult[V, T]]` containing the traversal result or a failure.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def vertexMappedTraversalBfs[T](fulfill: V => T)(start: V)(using random: Random = Random()): Try[TraversalResult[V, T]] =
    Try(BFSTraversal(fulfill).run(this)(start))

  /**
   * Retrieves the connexions (edges) reachable from `start` via DFS.
   *
   * @param start  the starting vertex.
   * @param random the generator determining adjacency order. Which predecessor each vertex
   *               records depends on that order, so a caller wanting a reproducible parent
   *               map must have a `given Random` in scope here (#67).
   *
   * @tparam E the type of the edges in the graph.
   * @return a `Connexions[V, E]` object representing the discovered connexions.
   * @note Result: varies with adjacency order; pin a seed with `given Random` to fix it.
   */
  def getConnexions[E](start: V)(using random: Random = Random()): Connexions[V, E] = {
    // This ran a hand-rolled DFS until 1.16.0, because the engine could not express it: the method
    // needs the incoming EDGE, and Visitor has no notion of an edge -- `Neighbours` yields nodes.
    // That is still true, and this now runs on the engine anyway. See #53.
    //
    // The route is the one Dijkstra and Prim have always used, which #53 did not list among its
    // options: keep the edge bookkeeping BESIDE the engine rather than inside it.
    // `WeightedTraversal` owns a mutable `pred` map and exposes it through `Evaluable`; Visitor
    // still sees only nodes. The unweighted case needs the same trick in a simpler form, since the
    // DFS tree parent now comes back from the engine for free.
    //
    // ONE shuffled adjacency list per vertex, materialised on first use, and the SAME list is both
    // walked by the engine and consulted afterwards. That is what makes this correct, and it is
    // precisely the objection #53 raises against looking the edge up by its endpoints:
    //
    //   "it is whichever adjacency runs u -> v. That is unambiguous only if there is at most one
    //    such edge. There is not. [...] So the lookup can return the wrong edge, silently."
    //
    // Sound against a lookup that re-reads the graph, because #184 established that `fromTriplets`
    // does build parallel edges. It does not apply here. Among duplicates the engine expands the
    // one it meets FIRST -- `dfsTracking` pushes `childFrames ::: rest` and pops the head -- and
    // `find` returns the first match in that same list. They cannot disagree, because there is only
    // one list. Re-deriving it per call is what would reintroduce the ambiguity, since
    // `filteredAdjacencies` shuffles afresh on every call.
    val adjacencies = mutable.Map.empty[V, List[Adjacency[V]]]

    def adjacenciesOf(v: V): List[Adjacency[V]] =
      adjacencies.getOrElseUpdate(v, filteredAdjacencies(_ => true)(v).toList)

    given GraphNeighbours[V] = (v: V) => adjacenciesOf(v).iterator.map(_.vertex)

    // Named rather than taken from Visitor's top-level given, which a wildcard import does not
    // bring into scope in Scala 3 (it would need `import ...given`).
    given VisitedSet[V] = VisitedSet.empty[V]

    // The journal's values are not wanted -- only the came-from map is -- but a JournaledVisitor
    // needs an Evaluable, so this is the identity one.
    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)

    // `withListJournalAndCameFrom` records the EXPLORATION parent (`CameFromJournal.exploration`,
    // last writer wins), which is the DFS tree and not the discovery star. That distinction is
    // Visitor 1.10.0's fix for #146, and it is what makes this equivalent to the loop it replaces:
    // the old stack recorded the adjacency on the frame it popped, and the frame popped for a
    // vertex is the one pushed by its last discoverer.
    // `Traversal.dfs` directly, NOT this trait's own `dfs`: that one derives its `GraphNeighbours`
    // from `adjacentVertices`, which shuffles afresh, and the cached list above would then not be
    // the list the engine walked -- which is the whole of the argument two paragraphs up.
    val visitor = JournaledVisitor.withListJournalAndCameFrom[V, V]
    val parents: Map[V, V] =
      Traversal.dfs(start, visitor).asInstanceOf[JournaledVisitor[V, V, ?]].cameFrom.getOrElse(Map.empty)

    // `start` is absent from the came-from map, being the root, so no filtering is needed here --
    // the old loop recorded it with a `None` incoming adjacency and dropped it in this same fold.
    parents.foldLeft[Connexions[V, E]](Connexions.empty[V, E]) {
      case (acc, (child, parent)) =>
        adjacenciesOf(parent).find(_.vertex == child) match
          case Some(AdjacencyEdge(connexion, _)) =>
            acc.addConnexion(child, connexion)
          case _ =>
            acc
    }
  }

  /**
   * Derives a `GraphNeighbours[V]` instance from `adjacentVertices`.
   * Used internally by the default implementations of `vertexMappedTraversalDfs` and
   * `vertexMappedTraversalBfs`.
   *
   * `getConnexions` deliberately does NOT use this, although it is a traversal of the same shape
   * (#53). It needs the adjacency it followed and not merely the vertex, so it builds its own
   * `GraphNeighbours` over a materialised adjacency list -- which this one, deriving from
   * `adjacentVertices`, reshuffles on every call.
   *
   * Narrowed from public to `protected[core]` in 1.12.0 (#93). It is derived state — a type class
   * instance built from `adjacentVertices` — rather than anything a caller of a graph needs, and
   * it was public only because narrowing it was awkward.
   *
   * `protected[core]` rather than a plain `protected`, which is what the old CONSIDER here asked
   * for and could not have. Of the two call sites, `VertexMap` is a subclass and so would satisfy
   * a plain `protected`, but `GraphNeighboursTraversal` is not: it holds a `Traversable[V]` as a
   * field and reads `traversable.graphNeighbours` off that other instance, which plain `protected`
   * forbids. That is what the old note meant by "requires multiple instances in each type of
   * Traversal" — the alternative was to give every traversal class its own instance. Widening to
   * the package costs nothing, since both call sites live in `core`, and avoids that entirely.
   *
   * NOTE: do not be tempted to add a default Random implementation for this context.
   * We need to enforce consistency of Random instances. That was the reason this stayed public
   * while #67 was open — multiple Random-derived instances were dangerous — and #67 closed with
   * 1.11.0, so the reason is gone.
   */
  protected[core] def graphNeighbours(using random: Random): GraphNeighbours[V] =
    (v: V) => adjacentVertices(v)

  // traversalResult, which unwrapped a journal into a VertexTraversalResult, is gone with the
  // two bodies that used it: UnweightedTraversal.run does that unwrapping now, once.
}

/**
 * A trait representing a traversable structure that encompasses both vertices and edges.
 *
 * @tparam V the type of the vertices.
 * @tparam E the type of the attribute associated with an edge.
 */
trait EdgeTraversable[V, E] extends Traversable[V] {
  /**
   * Retrieves an iterator over all the edges in the graph.
   *
   * @return an `Iterator[Edge[V, E]]` over all edges.
   * @note Result: invariant.
   */
  def edges: Iterator[Edge[V, E]]

  /**
   * The *size* of the graph: the number of edges.
   *
   * Declared here rather than on `Traversable`, because counting edges requires knowing what an
   * edge is. `Traversable` does not: a `VertexMap` is one, and has no idea whether an adjacency
   * it holds is half of an undirected edge or the whole of a directed one. Putting the count on
   * `Traversable` is what forced `VertexMap` to carry the mutable `edgeCount` that gave wrong
   * answers until 1.9.0.
   *
   * @return the number of edges in the graph.
   * @note Result: invariant.
   */
  def size: Int

  // `M`, a deprecated alias for `size` since 1.9.0, was removed in 1.14.0 (#160), with `N`.
}

/**
 * Represents an abstract class for implementing traversal mechanisms on a given traversable structure.
 * The common feature of subclasses is that they all delegate to the `graphNeighbours` method for the GraphNeighbours typeclass.
 *
 * @tparam V the type of the vertices in the traversable structure
 * @tparam R the type representing the result of the traversal
 * @param traversable the traversable structure containing the vertices
 * @param random      an implicit random number generator used in the traversal logic
 */
abstract class GraphNeighboursTraversal[V, R](traversable: Traversable[V])(using random: Random) {
  given nbrs: GraphNeighbours[V] = traversable.graphNeighbours

  def traversal: R
}

/**
 * An abstract class that extends the functionality of `GraphNeighboursTraversal` by incorporating
 * an evaluable mechanism for the vertices of the graph. This class allows the evaluation of graph
 * vertices to produce a value of type `T` through the provided fulfillment function.
 *
 * @tparam V The type representing a vertex in the graph.
 * @tparam T The type produced when a vertex is evaluated.
 * @tparam R The type representing the result of the traversal operation.
 * @param fulfill     A function that maps a vertex of type `V` to a value of type `T`.
 * @param traversable A traversable collection of vertices of type `V` representing the graph.
 */
abstract class EvaluableGraphNeighboursTraversal[V, T, R](fulfill: V => T)(traversable: Traversable[V])(using random: Random) extends
        GraphNeighboursTraversal[V, R](traversable) {
  given Evaluable[V, T] with
    def evaluate(v: V): Option[T] = Some(fulfill(v))
}