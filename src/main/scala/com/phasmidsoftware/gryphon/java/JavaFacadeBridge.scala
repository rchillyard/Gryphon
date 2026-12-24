package com.phasmidsoftware.gryphon.java

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import com.phasmidsoftware.gryphon.builder.GraphBuilder
// Deliberately not a wildcard, for the same reason as the traverse import below: package
// `...gryphon.java` has its own `Edge` and `Graph`, and Scala ranks a wildcard import ABOVE
// package members that come from a different file. So `core.*` rebinds `Edge` to `core.Edge[V, E]`
// and `materialise`'s `JavaList[Edge[V]]` stops compiling — which is exactly what happened.
import com.phasmidsoftware.gryphon.core.{AbstractGraph, AttributedDirectedEdge, EdgeGraph, EvaluableGraphNeighboursTraversal, GraphException, UndirectedEdge, Vertex, VertexMap}
import com.phasmidsoftware.gryphon.parse.Parseable
import scala.annotation.unused
// Kept to six selectors or fewer, and deliberately not a wildcard: this file is in package
// `...gryphon.java`, which has its own ShortestPaths, ConnectedComponents and TopologicalSort.
// A wildcard import has lower precedence than same-package definitions, so `ShortestPaths` would
// rebind to the Java façade class. BellmanFord, AcyclicShortestPaths, Boruvka and Kosaraju are
// written out in full at their use sites instead.
// TopologicalSort is deliberately not imported: the bridge reaches the ordering through
// `DirectedGraph.topologicalOrder`, which memoizes it, rather than running the algorithm (#139).
import com.phasmidsoftware.gryphon.traverse.{ConnectedComponents, MST, ShortestPaths}
// Visitor's own Monoid and Zero are hidden: Gryphon's algorithms take cats.kernel.Monoid now,
// and the wildcard would otherwise make the two ambiguous.
import cats.kernel.Monoid
import com.phasmidsoftware.visitor.core.{*, given}
import java.lang.{Integer as JavaInteger, Iterable as JavaIterable}
import java.util.function.{BinaryOperator as JavaBinaryOperator, Function as JavaFunction}
// Exactly six selectors, in one clause, because Codacy enforces two rules that leave no other
// option: more than six in a clause asks for a wildcard, and splitting the package across two
// clauses is itself a finding. A wildcard is not available, since every name here is renamed to
// stop java.util's List, Map and Set shadowing Scala's own. The two least-used names,
// ArrayList and Set, are therefore written out in full at their use sites.
import java.util.{Collections as JavaCollections, Comparator as JavaComparator, LinkedHashMap as JavaLinkedHashMap, List as JavaList, Map as JavaMap, Optional as JavaOptional}
import scala.jdk.CollectionConverters.*
import scala.util.{Random, Try}

/**
 * Internal Scala bridge used by the Java façade.
 *
 * All members are accessible from Java as static methods on `JavaFacadeBridge$`.
 * This object is package-private to `com.phasmidsoftware.gryphon.java`.
 *
 * All BFS and DFS traversals — both Option 1 and Option 3 — delegate to the
 * Scala Visitor engine using `CameFromJournal`. The start vertex is absent from
 * the came-from map in all cases, consistent with all other algorithm façades.
 *
 * Option 3 wraps the Java `Function<V, Iterable<V>>` into a Scala
 * `Neighbours[V, V]` given instance, then delegates to `Traversal.bfs`/`dfs`.
 * The overhead of the `asScala` iterator conversion is O(1) per neighbour visit
 * and negligible for all realistic graph sizes.
 *
 * ==Randomness: when a method takes a `java.util.Random`==
 *
 * Adjacency iteration is shuffled, and a Scala caller controls it with `given Random`. A Java
 * caller cannot write a `given`, so where the order can reach the result a method comes in a
 * pair: one taking the caller's generator, and one building a fresh unseeded one. Taking a
 * generator rather than a seed is deliberate — one generator can span several façade calls,
 * which is what a `given` does and what a `long seed` could not express.
 *
 * '''Adding a method? The rule is: does adjacency order reach what this method returns?'''
 *
 *  - '''Yes — give it the pair.''' `bfs`, `dfs`, `dfsAll`, `bfsUntil`, `dijkstraDouble`,
 *    `dijkstraCustom`, `primDouble`, `primCustom`, `kosaraju`, since 1.14.0 `bellmanFordDouble`
 *    and `bellmanFordCustom`, and since 1.15.0 `aStarDouble` and `aStarCustom`. For Dijkstra,
 *    Prim and Bellman-Ford the numbers do not vary —
 *    distances are distances, a minimum spanning tree is minimum — but which of several
 *    equal-cost trees or paths comes back does.
 *  - '''No, because nothing varies.''' `kruskal` and `boruvka` consult only `graph.edges` and
 *    never an adjacency iterator. `bfsWithNeighbours` and `dfsWithNeighbours` take the caller's
 *    own neighbour function and never consult the graph's adjacencies. `connectedComponents`
 *    returns only the component map, whose ids come from walking a Set — even though the
 *    `connexions` tree that `ConnectedComponents.components` also carries does vary, and does
 *    take a generator (#143). The question is about what the method *returns*, not what the
 *    algorithm computes.
 *  - '''No, although it DOES vary — the third column, and the one to be careful with.'''
 *    `topologicalSort` and `acyclicShortestPaths*` both vary, and neither can be pinned. Both
 *    get their order from `DirectedGraph.topologicalOrder`, a memoized `lazy val`, and a `val`
 *    takes no `using` clause, so no generator can reach it. Repeated calls within a run agree;
 *    a different run may memoize a different valid order.
 *
 *    '''A `Random` overload would not fix this and must not be added as though it did.''' For
 *    `acyclicShortestPaths` the only order a generator could reach is the edge order within a
 *    vertex — and that is '''not''' inert, though it was believed to be until #184. Two edges
 *    compete only as parallel edges to one target, which was thought unbuildable on a misreading
 *    of #57; `fromTriplets` builds them happily. The old measurement used a diamond, which has no
 *    parallel edges and so could not have varied. So these methods DO take the generator pair,
 *    as of 1.15.0, and the third column below is about the topological order alone.
 *
 *    '''What 1.15.0 added instead is an ORDER overload, which is a different thing.'''
 *    `acyclicShortestPaths*` now also accept the topological order itself, so a Java caller who
 *    wants a reproducible answer computes one with `topologicalSort(graph, random)` — which is
 *    seedable — and passes it in. That names the mechanism rather than implying one: the order is
 *    what decides the answer, so the order is the parameter, and it is validated on arrival
 *    rather than trusted. The generator pair is still absent here, and still should be. See #158.
 *  - '''How two of these got into the wrong column, and how to avoid repeating it.''' Through
 *    1.13.x this list said `bellmanFord` and `acyclicShortestPaths` relax over all edges and so
 *    could not be affected by adjacency order. False: both call `filteredAdjacencies` per
 *    vertex. The claim was true of the *distances* and was carried over to the *predecessors*,
 *    which is where the variation actually lives. It was stated from reading signatures instead
 *    of following the calls (#154). Two tells, both mechanical: grep the Scala method's
 *    transitive body for `adjacentVertices` or `filteredAdjacencies` to find what consults the
 *    order — then, before adding a pair, '''measure''' that a seed changes the answer. The
 *    second step is what separates `bellmanFord`, where it does, from `acyclicShortestPaths`,
 *    where it does not.
 *
 * Until 1.13.0 there were no pairs: the façade pinned `Random(0)` at ten sites, and `Random(42)`
 * at one for no reason anyone recorded. That bought reproducibility by telling Java users
 * something false — that `dfs` and `bfs` return a particular order. They do not, and the Scala
 * API has never claimed they do. See #141 and #142.
 */
private[java] object JavaFacadeBridge:

  // ---------------------------------------------------------------------------
  // BFS — Option 1: graph's own adjacency
  // ---------------------------------------------------------------------------

  /**
   * Runs BFS from `start` on the materialised Scala graph.
   * The start vertex is absent from the returned came-from map.
   */
  // The first of the paired methods; the rule deciding which methods get a pair is in this
  // object's scaladoc, under "Randomness".
  def bfs[V](scalaGraph: AbstractGraph[V], start: V): JavaMap[V, V] =
    bfs(scalaGraph, start, java.util.Random())

  def bfs[V](scalaGraph: AbstractGraph[V], start: V, jr: java.util.Random): JavaMap[V, V] =
    given Random = Random(jr)

    new EvaluableGraphNeighboursTraversal[V, V, JavaMap[V, V]](identity)(scalaGraph) {
      def traversal: JavaMap[V, V] =
        val visitor = JournaledVisitor.withQueueJournalAndCameFrom[V, V]
        // The seven casts to JournaledVisitor in this file are all the same thing, and none is
        // removable here: Visitor's `Traversal.bfs`/`dfs` are declared to return `Visitor[V, Mapped[V, R], J]`,
        // the supertype, while the journal — the whole point of the call — is only reachable on the
        // JournaledVisitor subtype. The fix belongs in Visitor's signatures, not in this file.
        val result = Traversal.bfs(start, visitor).asInstanceOf[JournaledVisitor[V, V, ?]]
        cameFromToJavaMap(result)
    }.traversal

  // ---------------------------------------------------------------------------
  // BFS — Option 3: custom neighbour function
  // ---------------------------------------------------------------------------

  /**
   * Runs BFS from `start` using a caller-supplied neighbour function,
   * wrapped into a Scala `Neighbours[V, V]` given instance.
   * The start vertex is absent from the returned came-from map.
   */
  def bfsWithNeighbours[V](
                                  @unused scalaGraph: AbstractGraph[V],
                                  start: V,
                                  neighboursFn: JavaFunction[V, JavaIterable[V]]
                          ): JavaMap[V, V] =

    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)
    given Neighbours[V, V] with
      def neighbours(v: V): Iterator[V] =
        neighboursFn.apply(v).iterator().asScala
    val visitor = JournaledVisitor.withQueueJournalAndCameFrom[V, V]
    val result = Traversal.bfs(start, visitor)
            .asInstanceOf[JournaledVisitor[V, V, ?]]
    cameFromToJavaMap(result)

  // ---------------------------------------------------------------------------
  // DFS — Option 1: graph's own adjacency
  // ---------------------------------------------------------------------------

  /**
   * Runs DFS from `start` on the materialised Scala graph, returning a Java
   * came-from map. The start vertex is absent — it has no predecessor.
   *
   * @param scalaGraph the materialised Scala graph.
   * @param start      the source vertex.
   * @tparam V the vertex type.
   * @return an unmodifiable Java `Map<V, V>` came-from map.
   */
  def dfs[V](scalaGraph: AbstractGraph[V], start: V): JavaMap[V, V] =
    dfs(scalaGraph, start, java.util.Random())

  def dfs[V](scalaGraph: AbstractGraph[V], start: V, jr: java.util.Random): JavaMap[V, V] =
    given Random = Random(jr)

    new EvaluableGraphNeighboursTraversal[V, V, JavaMap[V, V]](identity)(scalaGraph) {
      def traversal: JavaMap[V, V] =
        val visitor = JournaledVisitor.withListJournalAndCameFrom[V, V]
        val result = Traversal.dfs(start, visitor)
                .asInstanceOf[JournaledVisitor[V, V, ?]]
        cameFromToJavaMap(result)
    }.traversal

  // ---------------------------------------------------------------------------
  // DFS — Option 3: custom neighbour function
  // ---------------------------------------------------------------------------

  /**
   * Runs DFS from `start` using a caller-supplied neighbour function,
   * wrapped into a Scala `Neighbours[V, V]` given instance.
   * The start vertex is absent from the returned came-from map.
   */
  def dfsWithNeighbours[V](
                                  @unused scalaGraph: AbstractGraph[V],
                                  start: V,
                                  neighboursFn: JavaFunction[V, JavaIterable[V]]
                          ): JavaMap[V, V] =
    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)
    given Neighbours[V, V] with
      def neighbours(v: V): Iterator[V] =
        neighboursFn.apply(v).iterator().asScala
    val visitor = JournaledVisitor.withListJournalAndCameFrom[V, V]
    val result = Traversal.dfs(start, visitor)
            .asInstanceOf[JournaledVisitor[V, V, ?]]
    cameFromToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Graph file reader
  // ---------------------------------------------------------------------------

  /**
   * Loads an undirected weighted graph from a resource and returns both the
   * Scala graph and a Java edge list extracted from it.
   * The edge list is used to populate WeightedGraph.weightedEdges so that
   * algorithm bridge methods that require it work correctly.
   */
  /**
   * Unwraps a `Try` for a Java caller, turning a `Failure` into a `GryphonException` rather than
   * rethrowing whatever the failure held.
   *
   * `Try.get` rethrows the Scala throwable as it stands — a `GraphException`, a parse error, or
   * anything else — which a Java caller can only catch as `RuntimeException`, and can only tell
   * apart by matching on the message or by naming a Scala class this facade otherwise hides.
   * `GryphonException` is nameable and unchecked, and keeps the original as its cause, so nothing
   * that was reachable before is lost. See issue #105.
   *
   * @param resourceName the resource being loaded, named in the message so the caller knows which.
   * @param ty           the result of the Scala call.
   * @tparam T the type of graph being loaded.
   * @return the value, if the call succeeded.
   * @throws GryphonException if it did not.
   */
  private def orThrow[T](resourceName: String)(ty: Try[T]): T = ty match
    case scala.util.Success(t) =>
      t
    case scala.util.Failure(x) =>
      throw GryphonException(s"could not load graph from resource '$resourceName': ${x.getMessage}", x)

  def undirectedWeightedFromResource(resourceName: String
                                    ): (UndirectedGraph[Int, Double], JavaList[WeightedEdge[Int, Double]]) =
    val g = orThrow(resourceName)(GraphBuilder.undirected[Int, Double].fromResource(resourceName))
    (g, extractWeightedEdges(g))

  def directedWeightedFromResource(resourceName: String
                                  ): (DirectedGraph[Int, Double], JavaList[WeightedEdge[Int, Double]]) =
    val g = orThrow(resourceName)(GraphBuilder.directed[Int, Double].fromResource(resourceName))
    (g, extractWeightedEdges(g))

  def undirectedWeightedFromResourceCustom[V, E](
                                                        resourceName: String,
                                                        vertexParser: JavaFunction[String, V],
                                                        edgeParser: JavaFunction[String, E]
                                                ): (UndirectedGraph[V, E], JavaList[WeightedEdge[V, E]]) =
    given Parseable[V] = asParseable(vertexParser, """\w+""")

    given Parseable[E] = asParseable(edgeParser, """(\d+(\.\d*)?|\d*\.\d+)""")

    val g = orThrow(resourceName)(GraphBuilder.undirected[V, E].fromResource(resourceName))
    (g, extractWeightedEdges(g))

  def directedWeightedFromResourceCustom[V, E](
                                                      resourceName: String,
                                                      vertexParser: JavaFunction[String, V],
                                                      edgeParser: JavaFunction[String, E]
                                              ): (DirectedGraph[V, E], JavaList[WeightedEdge[V, E]]) =
    given Parseable[V] = asParseable(vertexParser, """\w+""")

    given Parseable[E] = asParseable(edgeParser, """(\d+(\.\d*)?|\d*\.\d+)""")

    val g = orThrow(resourceName)(GraphBuilder.directed[V, E].fromResource(resourceName))
    (g, extractWeightedEdges(g))

  /**
   * Extracts the edges from a Scala EdgeGraph as a Java List of WeightedEdge.
   * Only flipped=false adjacencies are included to avoid duplicates.
   */
  private def extractWeightedEdges[V, E](g: com.phasmidsoftware.gryphon.core.EdgeGraph[V, E]
                                        ): JavaList[WeightedEdge[V, E]] =
    val list = new java.util.ArrayList[WeightedEdge[V, E]]()
    g.edges.foreach { e =>
      list.add(new WeightedEdge[V, E](e.white, e.black, e.attribute))
    }
    JavaCollections.unmodifiableList(list)

  /**
   * Wraps a Java `Function<String, T>` into a `Parseable[T]`.
   * The regex must match exactly the tokens that `GraphParser` will see —
   * use `\\w+` for string vertex keys and the double regex for numeric weights.
   * Passing `.*` or `\\S+` causes comment lines starting with `//` to be
   * parsed as vertex tokens rather than filtered out.
   */
  private def asParseable[T](f: JavaFunction[String, T],
                             regexStr: String): Parseable[T] =
    new Parseable[T]:
      def parse(s: String): Try[T] = Try(f.apply(s))

      def regex: scala.util.matching.Regex = regexStr.r

      def message: String = "custom"

      def none: T = throw new UnsupportedOperationException("none not supported for custom Parseable")

  // ---------------------------------------------------------------------------
  // Materialisation — unweighted (Unit edge attribute)
  // ---------------------------------------------------------------------------

  /**
   * Builds an immutable Scala graph from the Java canonical edge list,
   * using `Unit` as the edge attribute type (for BFS/DFS).
   * Folds over `VertexMap.+[E]` directly to ensure both endpoints exist.
   *
   * `vertices` carries the façade's whole vertex set, so that a vertex added
   * with `addVertex` and never joined by an edge still exists in the Scala
   * graph. Without it such a vertex was silently dropped, and every algorithm
   * — the component count in particular — behaved as if it were not there.
   */
  def materialise[V](edges: JavaList[Edge[V]], vertices: java.util.Set[V], directed: Boolean): AbstractGraph[V] =
    if directed then
      val vm = edges.asScala.foldLeft(VertexMap[V]) { (vm, e) =>
        vm + AttributedDirectedEdge(None, e.from, e.to)
      }
      DirectedGraph[V, Unit](withIsolatedVertices(vm, vertices))
    else
      val g = edges.asScala.foldLeft(UndirectedGraph[V, Unit](VertexMap[V])) { (g, e) =>
        g.addEdge(UndirectedEdge((), e.from, e.to))
      }
      UndirectedGraph[V, Unit](withIsolatedVertices(g.vertexMap, vertices))

  /**
   * Adds any vertex of `vertices` that the edges did not already introduce.
   * Vertices already present are left alone, so their adjacencies survive.
   */
  private def withIsolatedVertices[V](vm: VertexMap[V], vertices: java.util.Set[V]): VertexMap[V] =
    vertices.asScala.foldLeft(vm) { (acc, v) =>
      if acc.get(v).isDefined then acc else acc + Vertex.createWithBag(v)
    }

  // ---------------------------------------------------------------------------
  // Materialisation — typed weighted directed
  // ---------------------------------------------------------------------------

  /**
   * The directed Scala graph for `edges`.
   *
   * A façade passes its graph's [[WeightedEdgeSnapshot]], which builds this once and keeps it, so
   * repeated calls on an unchanged graph do not rebuild it (#223). Any other list is built from
   * each time, as before.
   */
  private def materialiseWeighted[V, E](edges: JavaList[WeightedEdge[V, E]]): DirectedGraph[V, E] =
    edges match
      case s: WeightedEdgeSnapshot[V @unchecked, E @unchecked] =>
        s.directedGraph(() => buildWeighted(s, s.vertices())).asInstanceOf[DirectedGraph[V, E]]
      case _ =>
        buildWeighted(edges, JavaCollections.emptySet[V]())

  /**
   * Build a directed Scala graph from `edges`, with any of `vertices` the edges leave out, as
   * `materialise` does for unweighted graphs.
   */
  private def buildWeighted[V, E](edges: JavaList[WeightedEdge[V, E]], vertices: java.util.Set[V]): DirectedGraph[V, E] =
    val vm = edges.asScala.foldLeft(VertexMap[V]) { (vm, e) =>
      vm + AttributedDirectedEdge(e.attribute, e.from, e.to)
    }
    DirectedGraph[V, E](withIsolatedVertices(vm, vertices))

  // ---------------------------------------------------------------------------
  // Materialisation — typed weighted undirected
  // ---------------------------------------------------------------------------

  /** As [[materialiseWeighted]], for an undirected graph. */
  private def materialiseWeightedUndirected[V, E](edges: JavaList[WeightedEdge[V, E]]): UndirectedGraph[V, E] =
    edges match
      case s: WeightedEdgeSnapshot[V @unchecked, E @unchecked] =>
        s.undirectedGraph(() => buildWeightedUndirected(s, s.vertices())).asInstanceOf[UndirectedGraph[V, E]]
      case _ =>
        buildWeightedUndirected(edges, JavaCollections.emptySet[V]())

  /** As [[buildWeighted]], for an undirected graph. */
  private def buildWeightedUndirected[V, E](edges: JavaList[WeightedEdge[V, E]], vertices: java.util.Set[V]): UndirectedGraph[V, E] =
    val vm = edges.asScala.foldLeft(VertexMap[V]) { (vm, e) =>
      vm + UndirectedEdge(e.attribute, e.from, e.to)
    }
    UndirectedGraph[V, E](withIsolatedVertices(vm, vertices))

  // ---------------------------------------------------------------------------
  // Dijkstra — Option 1: Double weights
  // ---------------------------------------------------------------------------

  def dijkstraDouble[V](
                               @unused scalaGraph: AbstractGraph[V],
                               edges: JavaList[WeightedEdge[V, Double]],
                               start: V
                       ): JavaMap[V, WeightedEdge[V, Double]] =
    dijkstraDouble(scalaGraph, edges, start, java.util.Random())

  def dijkstraDouble[V](
                               @unused scalaGraph: AbstractGraph[V],
                               edges: JavaList[WeightedEdge[V, Double]],
                               start: V,
                               jr: java.util.Random
                       ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    val weightedGraph = materialiseWeighted[V, Double](edges)
    val result = ShortestPaths.dijkstra[V, Double](weightedGraph, start)
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Dijkstra — Option 3: custom type, combine + zero + comparator
  // ---------------------------------------------------------------------------

  /**
   * Dijkstra requires both a `Monoid[E]` (combine + identity) for path cost
   * accumulation and an `Ordering[E]` for priority comparison.
   * Unlike Prim/Kruskal, Dijkstra cannot work with Ordering alone.
   */
  def dijkstraCustom[V, E](
                                  @unused scalaGraph: AbstractGraph[V],
                                  edges: JavaList[WeightedEdge[V, E]],
                                  start: V,
                                  combineFn: JavaBinaryOperator[E],
                                  zero: E,
                                  comparator: JavaComparator[E]
                          ): JavaMap[V, WeightedEdge[V, E]] =
    dijkstraCustom(scalaGraph, edges, start, combineFn, zero, comparator, java.util.Random())

  def dijkstraCustom[V, E](
                                  @unused scalaGraph: AbstractGraph[V],
                                  edges: JavaList[WeightedEdge[V, E]],
                                  start: V,
                                  combineFn: JavaBinaryOperator[E],
                                  zero: E,
                                  comparator: JavaComparator[E],
                                  jr: java.util.Random
                          ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    val weightedGraph = materialiseWeighted[V, E](edges)
    val result = ShortestPaths.dijkstra[V, E](weightedGraph, start)
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Dijkstra until a goal (#249) — Option 1 and Option 3
  // ---------------------------------------------------------------------------

  /**
   * As `dijkstraDouble`, stopping at the nearest vertex satisfying `goal`. The map covers only the
   * vertices settled before it; if no reachable vertex satisfies `goal`, it is the full tree.
   *
   * The goal arrives as a `Function` returning `java.lang.Boolean`, as `bfsUntil`'s does: the
   * Java side passes `goal::test`.
   */
  def dijkstraUntilDouble[V](
                                 @unused scalaGraph: AbstractGraph[V],
                                 edges: JavaList[WeightedEdge[V, Double]],
                                 start: V,
                                 goal: JavaFunction[V, java.lang.Boolean],
                                 jr: java.util.Random
                         ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    val weightedGraph = materialiseWeighted[V, Double](edges)
    val result = ShortestPaths.dijkstraUntil[V, Double](weightedGraph, start, v => goal.apply(v).booleanValue())
    edgeResultToJavaMap(result)

  /** As `dijkstraCustom`, stopping once `goal` is settled; see `dijkstraUntilDouble`. */
  def dijkstraUntilCustom[V, E](
                                    @unused scalaGraph: AbstractGraph[V],
                                    edges: JavaList[WeightedEdge[V, E]],
                                    start: V,
                                    goal: JavaFunction[V, java.lang.Boolean],
                                    combineFn: JavaBinaryOperator[E],
                                    zero: E,
                                    comparator: JavaComparator[E],
                                    jr: java.util.Random
                            ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    val weightedGraph = materialiseWeighted[V, E](edges)
    val result = ShortestPaths.dijkstraUntil[V, E](weightedGraph, start, v => goal.apply(v).booleanValue())
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // A* — Option 1: Double weights
  // ---------------------------------------------------------------------------

  /**
   * A* from `start` to `goal`, guided by `heuristic`.
   *
   * The heuristic must be CONSISTENT, not merely admissible: `h(v) <= cost(v, w) + h(w)` for
   * every edge. An inconsistent one returns a suboptimal path with nothing thrown, because the
   * engine will not re-open a settled vertex. Manhattan distance on a unit grid is consistent;
   * `v -> 0.0` is consistent and makes this Dijkstra.
   *
   * The map returned covers only the region A* settled, which is the point of using it — it is
   * not the full single-source tree `dijkstraDouble` gives.
   */
  def aStarDouble[V](
                            @unused scalaGraph: AbstractGraph[V],
                            edges: JavaList[WeightedEdge[V, Double]],
                            start: V,
                            goal: V,
                            // java.lang.Double, not Scala's: as a Java generic argument the
                            // latter erases to Object, and the Java caller's Function<V, Double>
                            // then will not match. The same erasure is why the Java side casts
                            // `weightedEdges()` to a raw List.
                            heuristic: JavaFunction[V, java.lang.Double]
                    ): JavaMap[V, WeightedEdge[V, Double]] =
    aStarDouble(scalaGraph, edges, start, goal, heuristic, java.util.Random())

  def aStarDouble[V](
                            @unused scalaGraph: AbstractGraph[V],
                            edges: JavaList[WeightedEdge[V, Double]],
                            start: V,
                            goal: V,
                            heuristic: JavaFunction[V, java.lang.Double],
                            jr: java.util.Random
                    ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    val weightedGraph = materialiseWeighted[V, Double](edges)
    val result = ShortestPaths.aStar[V, Double](weightedGraph, start, goal, v => heuristic.apply(v).doubleValue())
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // A* — Option 3: custom type, combine + zero + comparator
  // ---------------------------------------------------------------------------

  /**
   * As `dijkstraCustom`, with a goal and a heuristic. The same consistency requirement applies,
   * and `combineFn` is what adds `h(v)` to the cost so far, so it must agree with the comparator.
   */
  def aStarCustom[V, E](
                               @unused scalaGraph: AbstractGraph[V],
                               edges: JavaList[WeightedEdge[V, E]],
                               start: V,
                               goal: V,
                               heuristic: JavaFunction[V, E],
                               combineFn: JavaBinaryOperator[E],
                               zero: E,
                               comparator: JavaComparator[E]
                       ): JavaMap[V, WeightedEdge[V, E]] =
    aStarCustom(scalaGraph, edges, start, goal, heuristic, combineFn, zero, comparator, java.util.Random())

  def aStarCustom[V, E](
                               @unused scalaGraph: AbstractGraph[V],
                               edges: JavaList[WeightedEdge[V, E]],
                               start: V,
                               goal: V,
                               heuristic: JavaFunction[V, E],
                               combineFn: JavaBinaryOperator[E],
                               zero: E,
                               comparator: JavaComparator[E],
                               jr: java.util.Random
                       ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    val weightedGraph = materialiseWeighted[V, E](edges)
    val result = ShortestPaths.aStar[V, E](weightedGraph, start, goal, v => heuristic.apply(v))
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Prim — Option 1: Double weights
  // ---------------------------------------------------------------------------

  def primDouble[V](
                           @unused scalaGraph: AbstractGraph[V],
                           edges: JavaList[WeightedEdge[V, Double]],
                           start: V
                   ): JavaMap[V, WeightedEdge[V, Double]] =
    primDouble(scalaGraph, edges, start, java.util.Random())

  def primDouble[V](
                           @unused scalaGraph: AbstractGraph[V],
                           edges: JavaList[WeightedEdge[V, Double]],
                           start: V,
                           jr: java.util.Random
                   ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    // Prim compares edge weights and never accumulates them, so only `empty` is ever used.
    // Cats has no identity-only type class — a lone identity satisfies no law — so this is a
    // Monoid whose combine is the honest one for Double rather than a stub.
    val weightedGraph = materialiseWeightedUndirected[V, Double](edges)
    val result = MST.prim[V, Double](weightedGraph, start)
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Prim — Option 3: custom type, Comparator only
  // ---------------------------------------------------------------------------

  /**
   * Prim uses edge weight for priority comparison only — costs are never
   * accumulated. Only `Ordering[E]` is needed; the `Monoid.combine` stub
   * returns `identity` and is never called.
   */
  def primCustom[V, E](
                              @unused scalaGraph: AbstractGraph[V],
                              edges: JavaList[WeightedEdge[V, E]],
                              start: V,
                              comparator: JavaComparator[E]
                      ): JavaMap[V, WeightedEdge[V, E]] =
    primCustom(scalaGraph, edges, start, comparator, java.util.Random())

  def primCustom[V, E](
                              @unused scalaGraph: AbstractGraph[V],
                              edges: JavaList[WeightedEdge[V, E]],
                              start: V,
                              comparator: JavaComparator[E],
                              jr: java.util.Random
                      ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    // As above, Prim never accumulates, so combine is never called; with a caller-supplied
    // attribute type there is nothing sensible to combine with, so it returns empty.
    given Monoid[E] with
      def empty: E = edges.get(0).attribute

      def combine(x: E, y: E): E = empty
    val weightedGraph = materialiseWeightedUndirected[V, E](edges)
    val result = MST.prim[V, E](weightedGraph, start)
    edgeResultToJavaMap(result)

  // ---------------------------------------------------------------------------
  // Kruskal — Option 1: Double weights
  // ---------------------------------------------------------------------------

  def kruskalDouble[V](
                              edges: JavaList[WeightedEdge[V, Double]]
                      ): JavaList[WeightedEdge[V, Double]] =
    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    val weightedGraph = materialiseWeightedUndirected[V, Double](edges)
    val result = MST.kruskal(weightedGraph)
    mstSeqToJavaList(result.toSeq)

  // ---------------------------------------------------------------------------
  // Kruskal — Option 3: custom type, Comparator only
  // ---------------------------------------------------------------------------

  /**
   * Kruskal sorts edges by weight for comparison only — costs are never
   * accumulated. Only `Ordering[E]` is needed.
   */
  def kruskalCustom[V, E](
                                 edges: JavaList[WeightedEdge[V, E]],
                                 comparator: JavaComparator[E]
                         ): JavaList[WeightedEdge[V, E]] =
    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    val weightedGraph = materialiseWeightedUndirected[V, E](edges)
    val result = MST.kruskal(weightedGraph)
    mstSeqToJavaList(result.toSeq)


  // ---------------------------------------------------------------------------
  // Boruvka — Option 1: Double weights
  // ---------------------------------------------------------------------------

  def boruvkaDouble[V](
                              edges: JavaList[WeightedEdge[V, Double]]
                      ): JavaList[WeightedEdge[V, Double]] =
    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    val weightedGraph = materialiseWeightedUndirected[V, Double](edges)
    val result = com.phasmidsoftware.gryphon.traverse.MST.boruvka(weightedGraph)
    mstSeqToJavaList(result.toSeq)

  // ---------------------------------------------------------------------------
  // Boruvka — Option 3: custom type, Comparator only
  // ---------------------------------------------------------------------------

  /**
   * Borůvka selects minimum-weight crossing edges — costs are never accumulated.
   * Only `Ordering[E]` is needed; the `Monoid.combine` stub is never called.
   */
  def boruvkaCustom[V, E](
                                 edges: JavaList[WeightedEdge[V, E]],
                                 comparator: JavaComparator[E]
                         ): JavaList[WeightedEdge[V, E]] =
    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = edges.get(0).attribute

      def combine(x: E, y: E): E = empty
    val weightedGraph = materialiseWeightedUndirected[V, E](edges)
    val result = com.phasmidsoftware.gryphon.traverse.MST.boruvka(weightedGraph)
    mstSeqToJavaList(result.toSeq)

  // ---------------------------------------------------------------------------
  // Bellman-Ford — Option 1: Double weights
  // ---------------------------------------------------------------------------

  /**
   * Shortest paths allowing negative edge weights.
   * Empty if a negative cycle is reachable from `start`.
   *
   * Paired since 1.14.0: relaxation reads `filteredAdjacencies` per vertex, so the distances are
   * invariant but the recorded predecessors are not. See this object's "Randomness" scaladoc,
   * and #154.
   */
  def bellmanFordDouble[V](
                                  edges: JavaList[WeightedEdge[V, Double]],
                                  start: V
                          ): JavaOptional[JavaMap[V, WeightedEdge[V, Double]]] =
    bellmanFordDouble(edges, start, java.util.Random())

  def bellmanFordDouble[V](
                                  edges: JavaList[WeightedEdge[V, Double]],
                                  start: V,
                                  jr: java.util.Random
                          ): JavaOptional[JavaMap[V, WeightedEdge[V, Double]]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    optionalEdgeResult(com.phasmidsoftware.gryphon.traverse.ShortestPaths.bellmanFord[V, Double](materialiseWeighted(edges), start))

  // ---------------------------------------------------------------------------
  // Bellman-Ford — Option 3: custom type, combine + zero + comparator
  // ---------------------------------------------------------------------------

  /**
   * As `bellmanFordDouble`, with a caller-supplied cost type. Like Dijkstra and
   * unlike Prim/Kruskal/Borůvka, Bellman-Ford accumulates costs, so it needs a
   * `Monoid` as well as an `Ordering`.
   */
  def bellmanFordCustom[V, E](
                                     edges: JavaList[WeightedEdge[V, E]],
                                     start: V,
                                     combineFn: JavaBinaryOperator[E],
                                     zero: E,
                                     comparator: JavaComparator[E]
                             ): JavaOptional[JavaMap[V, WeightedEdge[V, E]]] =
    bellmanFordCustom(edges, start, combineFn, zero, comparator, java.util.Random())

  def bellmanFordCustom[V, E](
                                     edges: JavaList[WeightedEdge[V, E]],
                                     start: V,
                                     combineFn: JavaBinaryOperator[E],
                                     zero: E,
                                     comparator: JavaComparator[E],
                                     jr: java.util.Random
                             ): JavaOptional[JavaMap[V, WeightedEdge[V, E]]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    optionalEdgeResult(com.phasmidsoftware.gryphon.traverse.ShortestPaths.bellmanFord[V, E](materialiseWeighted(edges), start))

  // ---------------------------------------------------------------------------
  // Acyclic shortest paths — Option 1: Double weights
  // ---------------------------------------------------------------------------

  /**
   * Shortest paths in a DAG, in topological order: linear time, and negative
   * weights are allowed because a DAG has no cycles.
   *
   * Deliberately NOT paired, and this is the one case where "no pair" does not mean "does not
   * vary". It does vary: which of several equal-cost paths comes back is decided by the
   * memoized `DirectedGraph.topologicalOrder`, so it is fixed per graph instance and arbitrary
   * across runs. A `java.util.Random` overload would not settle it, because a `lazy val` takes
   * no generator and the one order a generator could reach -- the edge order within a vertex --
   * is NOT inert here, contrary to what this said before #184: parallel edges to a single target
   * are the shape it decides, and `fromTriplets` builds those. Hence the generator pair.
   *
   * Offering the overload anyway would repeat the mistake 1.13.0 corrected, of giving a Java
   * caller an API that reads as a reproducibility guarantee and is not one. See #158, and the
   * reproducibility note on `ShortestPaths.acyclic`.
   */
  def acyclicShortestPathsDouble[V](
                                           edges: JavaList[WeightedEdge[V, Double]],
                                           start: V
                                   ): JavaMap[V, WeightedEdge[V, Double]] =
    acyclicShortestPathsDouble(edges, start, java.util.Random())

  /**
   * As above, drawing the edge order within each vertex from `jr`.
   *
   * These methods took no generator until 1.15.0, on the grounds that the only order one could
   * reach was inert. That was wrong: it rested on parallel edges being unbuildable, and they are
   * not -- `fromTriplets` builds them happily. Where two parallel edges tie on cost, which is
   * recorded depends on adjacency order, so a generator does reach the result. See #184.
   */
  def acyclicShortestPathsDouble[V](
                                           edges: JavaList[WeightedEdge[V, Double]],
                                           start: V,
                                           jr: java.util.Random
                                   ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.acyclic[V, Double](materialiseWeighted(edges), start))

  /**
   * As above, relaxing in the order the caller supplies rather than the graph's cached one.
   *
   * This is the reproducible form (#158). Compute `order` with `topologicalSort(graph, random)`,
   * which IS seedable, and the whole result becomes a function of inputs the caller controls.
   * The order is a plain vertex list, so it carries across the graph instance this bridge
   * materialises; it is validated against that graph, and an order that is not topological
   * throws rather than quietly producing a wrong answer.
   */
  def acyclicShortestPathsDouble[V](
                                           edges: JavaList[WeightedEdge[V, Double]],
                                           start: V,
                                           order: JavaList[V]
                                   ): JavaMap[V, WeightedEdge[V, Double]] =
    acyclicShortestPathsDouble(edges, start, order, java.util.Random())

  /**
   * The fully pinned form: your topological order, and your generator for the edge order within
   * each vertex. Both are needed, and #158 shipped only the first -- see #184.
   */
  def acyclicShortestPathsDouble[V](
                                           edges: JavaList[WeightedEdge[V, Double]],
                                           start: V,
                                           order: JavaList[V],
                                           jr: java.util.Random
                                   ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.acyclic[V, Double](materialiseWeighted(edges), start, order.asScala.toSeq))

  /**
   * Longest paths from `start` in a DAG with `Double` weights: `acyclicShortestPathsDouble` with
   * the relaxation ordering reversed, which is all `ShortestPaths.longestAcyclic` is (#204).
   * Reproducibility is exactly as for `acyclicShortestPathsDouble`: stable for one graph object,
   * arbitrary across them, and no `Random` form at the façade, since one could not settle it.
   */
  def longestAcyclicDouble[V](
                                     edges: JavaList[WeightedEdge[V, Double]],
                                     start: V
                             ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(java.util.Random())

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.longestAcyclic[V, Double](materialiseWeighted(edges), start))

  /** As above, relaxing in the caller's topological order: the reproducible form (#158, #204). */
  def longestAcyclicDouble[V](
                                     edges: JavaList[WeightedEdge[V, Double]],
                                     start: V,
                                     order: JavaList[V]
                             ): JavaMap[V, WeightedEdge[V, Double]] =
    given Random = Random(java.util.Random())

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.longestAcyclic[V, Double](materialiseWeighted(edges), start, order.asScala.toSeq))

  // ---------------------------------------------------------------------------
  // Acyclic shortest paths — Option 3: custom type
  // ---------------------------------------------------------------------------

  def acyclicShortestPathsCustom[V, E](
                                              edges: JavaList[WeightedEdge[V, E]],
                                              start: V,
                                              combineFn: JavaBinaryOperator[E],
                                              zero: E,
                                              comparator: JavaComparator[E]
                                      ): JavaMap[V, WeightedEdge[V, E]] =
    acyclicShortestPathsCustom(edges, start, combineFn, zero, comparator, java.util.Random())

  /** As above, drawing the edge order within each vertex from `jr` — see #184. */
  def acyclicShortestPathsCustom[V, E](
                                              edges: JavaList[WeightedEdge[V, E]],
                                              start: V,
                                              combineFn: JavaBinaryOperator[E],
                                              zero: E,
                                              comparator: JavaComparator[E],
                                              jr: java.util.Random
                                      ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.acyclic[V, E](materialiseWeighted(edges), start))

  /** As above, relaxing in the caller's order rather than the graph's cached one — see #158. */
  def acyclicShortestPathsCustom[V, E](
                                              edges: JavaList[WeightedEdge[V, E]],
                                              start: V,
                                              order: JavaList[V],
                                              combineFn: JavaBinaryOperator[E],
                                              zero: E,
                                              comparator: JavaComparator[E]
                                      ): JavaMap[V, WeightedEdge[V, E]] =
    // No givens here: this overload only forwards, and -Werror reports any it does not use.
    acyclicShortestPathsCustom(edges, start, order, combineFn, zero, comparator, java.util.Random())

  /** Your order and your generator: the fully pinned custom form — see #184. */
  def acyclicShortestPathsCustom[V, E](
                                              edges: JavaList[WeightedEdge[V, E]],
                                              start: V,
                                              order: JavaList[V],
                                              combineFn: JavaBinaryOperator[E],
                                              zero: E,
                                              comparator: JavaComparator[E],
                                              jr: java.util.Random
                                      ): JavaMap[V, WeightedEdge[V, E]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    edgeResultToJavaMap(com.phasmidsoftware.gryphon.traverse.ShortestPaths.acyclic[V, E](materialiseWeighted(edges), start, order.asScala.toSeq))

  // ---------------------------------------------------------------------------
  // Graph properties
  // ---------------------------------------------------------------------------

  /** The number of vertices, N in Sedgewick's notation. */
  def order[V](scalaGraph: AbstractGraph[V]): Int = scalaGraph.order

  /**
   * The number of edges, M in Sedgewick's notation.
   *
   * Needs an edge graph: from 1.9.0 the count lives on `EdgeTraversable`, because counting edges
   * requires knowing what an edge is. In Scala that is a compile-time matter; here, as everywhere
   * in the façade, it is a `GraphException`.
   */
  def size[V](scalaGraph: AbstractGraph[V]): Int =
    asEdgeGraph(scalaGraph, "size").size

  def degree[V](scalaGraph: AbstractGraph[V], v: V): Int =
    asUndirected(scalaGraph, "degree").degree(v)

  def maxDegree[V](scalaGraph: AbstractGraph[V]): Int =
    asUndirected(scalaGraph, "maxDegree").maxDegree

  def meanDegree[V](scalaGraph: AbstractGraph[V]): Double =
    asUndirected(scalaGraph, "meanDegree").meanDegree

  def numberOfSelfLoops[V](scalaGraph: AbstractGraph[V]): Int =
    asEdgeGraph(scalaGraph, "numberOfSelfLoops").numberOfSelfLoops

  /** Defined for both kinds of graph, unlike `degree`. */
  def inDegree[V](scalaGraph: AbstractGraph[V], v: V): Int =
    asEdgeGraph(scalaGraph, "inDegree").inDegree(v)

  /** Defined for both kinds of graph, unlike `degree`. */
  def outDegree[V](scalaGraph: AbstractGraph[V], v: V): Int =
    asEdgeGraph(scalaGraph, "outDegree").outDegree(v)

  private def asEdgeGraph[V](scalaGraph: AbstractGraph[V], method: String): EdgeGraph[V, ?] =
    scalaGraph match
      case eg: EdgeGraph[V, ?] @unchecked => eg
      case _ => throw GraphException(s"$method requires a graph with edges")

  def isCyclic[V](scalaGraph: AbstractGraph[V]): Boolean = scalaGraph.isCyclic

  /**
   * Undirected only. A Scala caller gets a compile error on a digraph; Java has no way to express
   * that, so the façade checks and throws, as it does for the degree family.
   */
  def isConnected[V](scalaGraph: AbstractGraph[V]): Boolean =
    asUndirected(scalaGraph, "isConnected").isConnected

  /** Undirected only; see `isConnected`. */
  def isBipartite[V](scalaGraph: AbstractGraph[V]): Boolean =
    asUndirected(scalaGraph, "isBipartite").isBipartite

  /**
   * Degree is defined for undirected graphs only: a vertex of a directed graph
   * has an in-degree and an out-degree, not one degree.
   */
  private def asUndirected[V](scalaGraph: AbstractGraph[V], method: String): UndirectedGraph[V, ?] =
    scalaGraph match
      case ug: UndirectedGraph[V, ?] @unchecked => ug
      case _ => throw GraphException(s"$method requires an undirected graph")

  // ---------------------------------------------------------------------------
  // DFS over every component
  // ---------------------------------------------------------------------------

  /**
   * Runs DFS from every vertex not already discovered, so the came-from map
   * covers the whole graph rather than one component. Each component's root is
   * absent from the map, as the start vertex is for a single DFS.
   */
  def dfsAll[V](scalaGraph: AbstractGraph[V]): JavaMap[V, V] =
    dfsAll(scalaGraph, java.util.Random())

  def dfsAll[V](scalaGraph: AbstractGraph[V], jr: java.util.Random): JavaMap[V, V] =
    given Random = Random(jr)

    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)
    val visitor = JournaledVisitor.withListJournalAndCameFrom[V, V]
    cameFromToJavaMap(scalaGraph.dfsAll(visitor).asInstanceOf[JournaledVisitor[V, V, ?]])

  // ---------------------------------------------------------------------------
  // BFS stopping at a goal
  // ---------------------------------------------------------------------------

  /**
   * Runs BFS from `start`, stopping as soon as `goal` holds for a vertex.
   * The came-from map then covers only what was discovered before stopping.
   */
  def bfsUntil[V](
                         scalaGraph: AbstractGraph[V],
                         start: V,
                         goal: JavaFunction[V, java.lang.Boolean]
                 ): JavaMap[V, V] =
    bfsUntil(scalaGraph, start, goal, java.util.Random())

  def bfsUntil[V](
                         scalaGraph: AbstractGraph[V],
                         start: V,
                         goal: JavaFunction[V, java.lang.Boolean],
                         jr: java.util.Random
                 ): JavaMap[V, V] =
    given Random = Random(jr)

    given Evaluable[V, V] with
      def evaluate(v: V): Option[V] = Some(v)
    val visitor = JournaledVisitor.withQueueJournalAndCameFrom[V, V]
    val result = scalaGraph.bfs(visitor)(start, v => goal.apply(v).booleanValue())
    cameFromToJavaMap(result.asInstanceOf[JournaledVisitor[V, V, ?]])

  // ---------------------------------------------------------------------------
  // ConnectedComponents
  // ---------------------------------------------------------------------------

  // No `java.util.Random` variant here, unlike the traversals above -- but not because the
  // generator does nothing. `ConnectedComponents.components` returns three views and they differ:
  // the `connexions` discovery tree varies with adjacency order (#143 made the generator reach
  // it), while `map` and `partition` do not.
  //
  // This method returns only the id map. So there is nothing here for a caller's generator to
  // change, and an overload taking one would be a lever connected to nothing -- which is a
  // statement about what this method exposes, not about what `components` computes. If the
  // facade ever exposes the tree, the overload comes with it.
  def connectedComponents[V](scalaGraph: AbstractGraph[V]): JavaMap[V, JavaInteger] =
    given scala.util.Random = scala.util.Random()

    val componentMap = ConnectedComponents.components[V, Unit](scalaGraph).map
    val javaMap = new JavaLinkedHashMap[V, JavaInteger]()
    componentMap.foreach { case (v, id) => javaMap.put(v, id) }
    JavaCollections.unmodifiableMap(javaMap)

  // ---------------------------------------------------------------------------
  // TopologicalSort
  // ---------------------------------------------------------------------------

  // `dg.topologicalOrder`, not `ScalaTopSort.sort(dg)`. They compute the same thing, but the
  // former is the lazy val #118 added and the latter runs the algorithm afresh every call.
  //
  // Calling the algorithm directly made #118 a Scala-only improvement, and the Java facade is
  // where it was needed most: `ShortestPaths.acyclic` tells Java callers in its own javadoc to
  // check `TopologicalSort.isDAG` first, and `isDAG` is `sort(graph).isPresent()`. So the idiom
  // the facade documents sorted, discarded the ordering, and then sorted again inside `acyclic`
  // -- which does use `topologicalOrder`. That is precisely the double sort #118 removed. See
  // #139.
  //
  // 1.14.0 weighed giving that up so a caller could seed the order, and declined: it would cost
  // every caller the saving in order to serve the few who want reproducibility. The price of
  // keeping it is that neither this method nor `acyclic` can be pinned at all, which the rule in
  // this object's scaladoc now records as a column of its own rather than leaving it to be read
  // as "does not vary". See #158.
  //
  // `TopologicalSortTest.repeated_sorts_of_one_graph_agree` guards this, and the graph it uses
  // is the whole point of it. Adjacency iteration is shuffled, and since #131 `sort` takes a
  // `Random` with a fresh default -- so running the algorithm twice on a shuffle-sensitive graph
  // with nothing in scope gives different valid orderings, while one lazy val cannot.
  //
  // The first version of that test used a four-vertex diamond and passed with this line
  // reverted, which nearly had me record the fix as unobservable. That graph's keySet order is
  // [1, 0, 2, 3], so the DFS from 1 records 3 and 1 before 0 is ever expanded, leaving it one
  // unvisited child and nothing to shuffle. The test now uses a source with four leaves, where
  // at least three children are unvisited whatever the start order.
  def topologicalSort[V](scalaGraph: AbstractGraph[V]): JavaOptional[JavaList[V]] =
    scalaGraph match
      case dg: com.phasmidsoftware.gryphon.adjunct.DirectedGraph[V, ?] @unchecked =>
        dg.topologicalOrder match
          case Right(order) =>
            JavaOptional.of(verticesToJavaList(order))
          case Left(_) =>
            // The cycle is dropped here and offered separately by `findCycle`; see
            // `optionalEdgeResult` for why the façade keeps its Optional shape.
            JavaOptional.empty()
      case _ =>
        throw com.phasmidsoftware.gryphon.core.GraphException("topologicalSort requires a DirectedGraph")

  /**
   * Copies a sequence of vertices into an unmodifiable Java list.
   *
   * The explicit lambda is not noise: `javaList.add` as a method value is ambiguous between
   * `add(V)` and `add(int, V)`, and the `val _` is there because `add` returns a boolean that
   * `-Wvalue-discard` would otherwise reject.
   */
  private def verticesToJavaList[V](vs: Seq[V]): JavaList[V] =
    val javaList = new java.util.ArrayList[V]()
    vs.foreach(v => { val _ = javaList.add(v) })
    JavaCollections.unmodifiableList(javaList)

  // ---------------------------------------------------------------------------
  // Cycles (#193)
  // ---------------------------------------------------------------------------
  // The Scala side returns Either and names the cycle; Java has no Either, so `topologicalSort`
  // and the `bellmanFord` family keep their Optional shape and the detail is offered here
  // instead. See `optionalEdgeResult` for why that trade was taken this way round.
  //
  // The list is the cycle's vertices, each once, with the edge from the last back to the first
  // closing it: [3, 6, 0] is the cycle 3 -> 6 -> 0 -> 3. Where it starts is an artefact of the
  // search and carries no meaning.

  /**
   * The cycle that makes a directed graph cyclic, or empty if it is a DAG.
   */
  def findCycle[V](scalaGraph: AbstractGraph[V]): JavaOptional[JavaList[V]] =
    scalaGraph match
      case dg: com.phasmidsoftware.gryphon.adjunct.DirectedGraph[V, ?] @unchecked =>
        dg.cycle match
          case Some(c) => JavaOptional.of(verticesToJavaList(c.vertices))
          case None => JavaOptional.empty()
      case _ =>
        throw com.phasmidsoftware.gryphon.core.GraphException("findCycle requires a DirectedGraph")

  def findNegativeCycleDouble[V](
                                        edges: JavaList[WeightedEdge[V, Double]],
                                        start: V
                                ): JavaOptional[JavaList[V]] =
    findNegativeCycleDouble(edges, start, java.util.Random())

  def findNegativeCycleDouble[V](
                                        edges: JavaList[WeightedEdge[V, Double]],
                                        start: V,
                                        jr: java.util.Random
                                ): JavaOptional[JavaList[V]] =
    given Random = Random(jr)

    given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

    cycleToJavaOptional(com.phasmidsoftware.gryphon.traverse.ShortestPaths.bellmanFord[V, Double](materialiseWeighted(edges), start))

  def findNegativeCycleCustom[V, E](
                                           edges: JavaList[WeightedEdge[V, E]],
                                           start: V,
                                           combineFn: JavaBinaryOperator[E],
                                           zero: E,
                                           comparator: JavaComparator[E],
                                           jr: java.util.Random
                                   ): JavaOptional[JavaList[V]] =
    given Random = Random(jr)

    given Ordering[E] = Ordering.comparatorToOrdering(using comparator)

    given Monoid[E] with
      def empty: E = zero

      def combine(x: E, y: E): E = combineFn.apply(x, y)
    cycleToJavaOptional(com.phasmidsoftware.gryphon.traverse.ShortestPaths.bellmanFord[V, E](materialiseWeighted(edges), start))

  /** The mirror image of `optionalEdgeResult`: keeps the Left and discards the Right. */
  private def cycleToJavaOptional[V, X](
                                               result: Either[com.phasmidsoftware.gryphon.core.Cycle[V], X]
                                       ): JavaOptional[JavaList[V]] =
    result match
      case Left(c) => JavaOptional.of(verticesToJavaList(c.vertices))
      case Right(_) => JavaOptional.empty()

  // ---------------------------------------------------------------------------
  // Kosaraju
  // ---------------------------------------------------------------------------

  def kosaraju[V](
                         @unused scalaGraph: AbstractGraph[V],
                         edges: JavaList[Edge[V]]
                 ): JavaMap[V, JavaInteger] =
    kosaraju(scalaGraph, edges, java.util.Random())

  // This pinned `Random(42)` where everything else pinned `Random(0)`, for no reason anyone
  // recorded -- see #141. Both are gone with #142.
  def kosaraju[V](
                         @unused scalaGraph: AbstractGraph[V],
                         edges: JavaList[Edge[V]],
                         jr: java.util.Random
                 ): JavaMap[V, JavaInteger] =
    given Random = Random(jr)

    val directedGraph: DirectedGraph[V, Unit] =
      scalaGraph match
        case dg: DirectedGraph[V, Unit] @unchecked =>
          dg
        case _ =>
          materialise(edges, JavaCollections.emptySet[V](), directed = true)
                  .asInstanceOf[DirectedGraph[V, Unit]]
    val result = com.phasmidsoftware.gryphon.traverse.StronglyConnectedComponents
            .kosaraju(directedGraph)
    val javaMap = new JavaLinkedHashMap[V, JavaInteger]()
    result.map.foreach { case (v, id) => javaMap.put(v, id) }
    JavaCollections.unmodifiableMap(javaMap)

  // ---------------------------------------------------------------------------
  // Result conversion — came-from map (BFS/DFS)
  // ---------------------------------------------------------------------------

  private def cameFromToJavaMap[V](
                                          result: JournaledVisitor[V, V, ?]
                                  ): JavaMap[V, V] =
    val javaMap = new JavaLinkedHashMap[V, V]()
    result.cameFrom.foreach { map =>
      map.foreach { case (v, from) => javaMap.put(v, from) }
    }
    JavaCollections.unmodifiableMap(javaMap)

  // ---------------------------------------------------------------------------
  // Result conversion — any vertex-keyed map of edges
  // ---------------------------------------------------------------------------

  /**
   * Converts a vertex-keyed traversal result into a Java map of `WeightedEdge`.
   * Serves the SPT (Dijkstra, Bellman-Ford, acyclic) and the MST map (Prim).
   * `TraversalResult` is invariant in its second parameter, hence the type
   * parameter `X` rather than plain `Edge[V, E]`.
   */
  private def edgeResultToJavaMap[V, E, X <: com.phasmidsoftware.gryphon.core.Edge[V, E]](
                                                                                                 result: com.phasmidsoftware.gryphon.core.TraversalResult[V, X]
                                                                                         ): JavaMap[V, WeightedEdge[V, E]] =
    val javaMap = new JavaLinkedHashMap[V, WeightedEdge[V, E]]()
    result.keySet.foreach { v =>
      result.vertexTraverse(v).foreach { e =>
        javaMap.put(v, new WeightedEdge[V, E](e.white, e.black, e.attribute))
      }
    }
    JavaCollections.unmodifiableMap(javaMap)

  /** As `edgeResultToJavaMap`, for an algorithm that may report failure. */
  // Takes the Either that `bellmanFord` returns since 1.16.0 (#193) and gives Java back an
  // Optional, deliberately dropping the negative cycle on the Left.
  //
  // Java has no Either, and the alternative -- throwing GryphonException with the cycle, as the
  // façade does for other failures -- would break every existing Java caller and the tests that
  // assert Optional.empty(). So the façade's shape is unchanged and the detail is offered
  // separately, through `findNegativeCycle` below. That is a second decision rather than a
  // consequence of the Scala one, and it was taken the conservative way round.
  private def optionalEdgeResult[V, E, X <: com.phasmidsoftware.gryphon.core.Edge[V, E]](
                                                                                                result: Either[com.phasmidsoftware.gryphon.core.Cycle[V], com.phasmidsoftware.gryphon.core.TraversalResult[V, X]]
                                                                                        ): JavaOptional[JavaMap[V, WeightedEdge[V, E]]] =
    result match
      case Right(r) => JavaOptional.of(edgeResultToJavaMap(r))
      case Left(_) => JavaOptional.empty()

  // ---------------------------------------------------------------------------
  // Result conversion — MST list (Kruskal)
  // ---------------------------------------------------------------------------

  private def mstSeqToJavaList[V, E](
                                            result: Seq[com.phasmidsoftware.gryphon.core.Edge[V, E]]
                                    ): JavaList[WeightedEdge[V, E]] =
    val javaList = new java.util.ArrayList[WeightedEdge[V, E]]()
    result.foreach { e =>
      javaList.add(new WeightedEdge[V, E](e.white, e.black, e.attribute))
    }
    JavaCollections.unmodifiableList(javaList)
