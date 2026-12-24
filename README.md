<img src="img/gryphon-logo.svg" width="500" alt="Gryphon logo"/>

[![Sonatype Central](https://maven-badges.sml.io/sonatype-central/com.phasmidsoftware/gryphon_3/badge.svg?color=blue)](https://central.sonatype.com/artifact/com.phasmidsoftware/gryphon_3)
[![API Docs](https://img.shields.io/badge/api-docs-blue)](https://rchillyard.github.io/Gryphon/latest/api/)
[![Java API Docs](https://img.shields.io/badge/java%20api-docs-orange)](https://rchillyard.github.io/Gryphon/latest/javadoc/)
[![Codacy Badge](https://app.codacy.com/project/badge/Grade/6a6fa4419f41403287ef19c619fd79a8)](https://app.codacy.com/gh/rchillyard/Gryphon/dashboard)
[![Codacy Coverage](https://app.codacy.com/project/badge/Coverage/6a6fa4419f41403287ef19c619fd79a8)](https://app.codacy.com/gh/rchillyard/Gryphon/dashboard)
[![CircleCI](https://dl.circleci.com/status-badge/img/gh/rchillyard/Gryphon/tree/main.svg?style=shield)](https://dl.circleci.com/status-badge/redirect/gh/rchillyard/Gryphon/tree/main)
[![GitHub Top Languages](https://img.shields.io/github/languages/top/rchillyard/Gryphon)](https://github.com/rchillyard/Gryphon)
[![GitHub](https://img.shields.io/github/license/rchillyard/Gryphon)](https://github.com/rchillyard/Gryphon/blob/main/LICENSE)
[![GitHub last commit](https://img.shields.io/github/last-commit/rchillyard/Gryphon)](https://github.com/rchillyard/Gryphon/commits/main)
[![GitHub issues](https://img.shields.io/github/issues-raw/rchillyard/Gryphon)](https://github.com/rchillyard/Gryphon/issues)
[![GitHub issues by-label](https://img.shields.io/github/issues/rchillyard/Gryphon/bug)](https://github.com/rchillyard/Gryphon/issues?q=is%3Aissue+is%3Aopen+label%3Abug)

A Scala 3 graph algorithms library built on the
[Visitor](https://github.com/rchillyard/Visitor) typeclass traversal engine.
Additionally, an API allowing easy access to the library from Java.

Gryphon provides clean, purely functional implementations of the classic graph
algorithms from Sedgewick & Wayne, *Algorithms* (4th ed.), Chapter 4.
All algorithms are implemented using Scala 3 idioms — typeclasses, `given`/`using`,
and clean architectural separation between graph structure and traversal logic.

Gryphon is also intended as an artefact of the [DSAIPG](https://github.com/rchillyard/DSAIPG) (Java) repository
that supports the author's own textbook: _Data Structures, Algorithms, and Invariants - a Practical Guide_
(published by Cognella, 2025), hereinafter referred to as DSAIPG.

---

## Getting Started

Gryphon is published on Maven Central. Add it to your `build.sbt`,
where `x.y.z` is the latest version on Maven Central: it's shown on the [Sonatype Central](https://central.sonatype.com/artifact/com.phasmidsoftware/gryphon_3) badge at the top of this page.

```scala
libraryDependencies += "com.phasmidsoftware" %% "gryphon" % "x.y.z"
```

Gryphon 1.6.0 and later need Scala 3.9 or later; for Scala 3.7 or 3.8, use 1.5.1.

Full Scaladoc is at <https://rchillyard.github.io/Gryphon/latest/api/>, and the Java façade's
Javadoc is at <https://rchillyard.github.io/Gryphon/latest/javadoc/>.

Gryphon requires **Scala 3** and depends on
[Visitor](https://github.com/rchillyard/Visitor) (`com.phasmidsoftware %% visitor`),
which is pulled in automatically.

---

## Algorithms

Gryphon implements all eleven graph algorithms from Chapter 4 of
Sedgewick & Wayne, *Algorithms* (4th ed.):

| # | Algorithm | Class / Object |
|---|-----------|----------------|
| 4.1 | Depth-first search | `Graph.dfs` / `Graph.dfsAll` |
| 4.2 | Breadth-first search | `Graph.bfs` |
| 4.3 | Connected components | `ConnectedComponents` |
| 4.4 | Reachability | `Graph.dfs` on `DirectedGraph` |
| 4.5 | Topological sort | `TopologicalSort` |
| 4.6 | Strongly connected components (Kosaraju–Sharir) | `Kosaraju` |
| 4.7 | Minimum spanning tree (Prim) | `MST.prim` |
| 4.8 | Minimum spanning tree (Kruskal) | `Kruskal` |
| — | Minimum spanning tree (Borůvka) | `Boruvka` |
| 4.9 | Shortest paths (Dijkstra) | `ShortestPaths.dijkstra` |
| 4.10 | Shortest paths in DAGs | `AcyclicShortestPaths` |
| 4.11 | Shortest paths (Bellman–Ford) | `BellmanFord` |
| — | Shortest path to one goal (A*) | `ShortestPaths.aStar` |
| — | Shortest path to the nearest goal (Dijkstra, stopping early) | `ShortestPaths.dijkstraUntil` |

Additionally, some algorithms and graph properties that are not directly covered in that chapter:

- **Cycle detection** — `Graph.isCyclic` (undirected and directed)
- **Bipartite checking** — `UndirectedGraph.isBipartite`
- **Connectivity** — `UndirectedGraph.isConnected`
- **Degree statistics** — `UndirectedGraph.degree`, `maxDegree`, `meanDegree`;
  `EdgeGraph.inDegree` and `outDegree`, which are defined for directed graphs too
- **Self-loop count** — `EdgeGraph.numberOfSelfLoops`
- **Union-Find** — `Connectivity` (used internally by Kruskal and Borůvka)
- **Graph reversal** — `DirectedGraph.reverse` (used internally by Kosaraju)

For the systematic comparison behind this list — every algorithm in Sedgewick & Wayne chapter 4
and in CLRS, each marked implemented, partial or missing, with the gaps named and sized — see
[docs/textbook-coverage.md](docs/textbook-coverage.md).

---

## Graph Types

Gryphon supports two concrete graph types, both backed by a `VertexMap`:

```scala
// Directed weighted graph
val g: DirectedGraph[Int, Double] = DirectedGraph.triplesToTryGraph(...).get

// Undirected weighted graph
val g: UndirectedGraph[Int, Double] = UndirectedGraph.triplesToTryGraph(...).get
```

Graphs are constructed from sequences of `Triplet[V, E, EdgeType]`, typically
parsed from a graph file using `GraphParser`:

```scala
val p = new GraphParser[Int, Double, EdgeType]
val triplets = TryUsing.tryIt(Try(Source.fromResource("mygraph.graph"))) { source =>
  p.parseSource[Triplet[Int, Double, EdgeType]](p.parseTriple)(source)
}.get
val graph = DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(triplets).get
```

### Graph file format

Graph files use a simple line-based format. Lines beginning with `//` are comments.

```
// Directed weighted graph
0 > 1 0.5
1 > 2 1.2
2 > 0 0.8
```

```
// Undirected weighted graph
0 = 1 0.16
1 = 2 0.19
```

The separator `>` means directed; `=` means undirected.

---

## Scala Usage Examples

### Depth-first and breadth-first search

```scala
given Evaluable[Int, Int] with
  def evaluate(v: Int): Option[Int] = Some(v)

val visitor = JournaledVisitor.withQueueJournal[Int, Int]

// DFS from vertex 0
val dfsResult = graph.dfs(visitor)(0)
val visited = dfsResult.result.map(_._1).toSet

// BFS from vertex 0
val bfsResult = graph.bfs(visitor)(0)

// DFS over all components
val allVisited = graph.dfsAll(visitor).result.map(_._1).toSet
```

> **These calls do not promise a particular order.** Adjacency iteration is shuffled, so
> a second run may visit vertices in a different — and equally valid — order. Put
> `given Random = Random(42)` in scope when you need one fixed answer. See
> [Randomised iteration, and how to pin it](#randomised-iteration-and-how-to-pin-it).

### Topological sort

```scala
TopologicalSort.sort(dag) match
  case Right(order) => println(s"Topological order: $order")
  case Left(cycle)  => println(s"Graph contains a cycle: $cycle")   // e.g. 3 -> 6 -> 0 -> 3
```

Since 1.16.0 the failure names the cycle rather than merely reporting one (#193). If that is all
you want, `TopologicalSort.findCycle(dag)` and `dag.cycle` give it directly, as an
`Option[Cycle[V]]`, without running a sort you are going to discard.

### Shortest paths (Dijkstra)

```scala
given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering
// Monoid[Double] comes from cats-kernel's implicit scope; no import is needed.

val result = ShortestPaths.dijkstra(graph, 0)   // graph must be a DirectedGraph
result.vertexTraverse(5).foreach(e => println(s"Shortest edge into 5: $e"))
```

### A* — the shortest path to ONE destination

`dijkstra` answers "how far is everything from the start". `aStar` answers "how do I
get to *this* vertex", and uses a heuristic to avoid settling the rest of the graph on
the way.

```scala
given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

// h must be CONSISTENT: h(v) <= cost(v, w) + h(w) for every edge.
// Manhattan distance on a grid whose cheapest step is 1 qualifies.
def manhattan(v: Int): Double = ???

val result = ShortestPaths.aStar(graph, start = 0, goal = 143, manhattan)
val path = TraversalResult.pathTo(result)(143)
```

Measured in `AStarSpec` on a 12x12 grid with an expensive wall: **62 vertices settled
with the Manhattan heuristic against 126 with none**, for the same optimal cost.

Two things to know before using it:

- **The heuristic must be consistent, not merely admissible.** The engine never re-opens
  a settled vertex, which is correct for a consistent heuristic. An inconsistent one
  returns a *suboptimal path and raises nothing* — `AStarSpec` asserts that, so the
  limitation is tested rather than only described. A constant zero is consistent, and
  turns `aStar` into Dijkstra-with-a-goal.
- **The tree it returns is partial by design.** Only the region A* settled appears, which
  is the whole point of using it. An absent vertex does not mean unreachable.

With no heuristic to hand, `ShortestPaths.dijkstraUntil(graph, start, _ == 143)` is Dijkstra
that stops once a vertex satisfying the predicate is settled. The goal is a predicate, as it is
for `bfs`, so it also finds the nearest of several targets. It returns the same cost to the
vertex it stops at as `dijkstra`, and its tree is partial in the same way. For a random goal it does about half the work: on random
digraphs in `DijkstraBench`, it settled 34–60% of the vertices `dijkstra` reached and ran
1.6–2.9 times faster (#249).

### Shortest paths in a DAG (handles negative weights)

```scala
val result = ShortestPaths.acyclic(dag, 0)
result.vertexTraverse(3).foreach(e => println(s"Shortest edge into 3: $e"))
```

The costs are invariant, but *which* of several equal-cost paths is reported depends on the
topological order — which this form takes from the graph's memoized one, so it is stable for
one graph instance and arbitrary across instances. To pin it, supply the order (#158):

```scala
given Random = Random(42)
ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag))   // reproducible
```

### Bellman–Ford (handles negative weights and detects negative cycles)

```scala
ShortestPaths.bellmanFord(graph, 0) match
  case Right(result) => result.vertexTraverse(3).foreach(println)
  case Left(cycle)   => println(s"Negative cycle: $cycle")   // e.g. 1 -> 2 -> 1
```

#### Choosing between them

On a DAG both work, and which is faster depends on the graph rather than on the
algorithm's complexity class.

`AcyclicShortestPaths` is O(V+E) whatever the shape: a topological sort, then one
pass relaxing each edge once. `BellmanFord` is queue-based, so its cost depends
on how often a vertex has to be re-relaxed — which depends entirely on how lucky
the queue order is. Measured on 1500-vertex DAGs:

| | `BellmanFord` | `AcyclicShortestPaths` |
|---|---|---|
| random DAG, 6000 edges, edges running low index → high | **1.7 ms** | 4.5 ms |
| a zero-cost chain plus an expensive direct edge to every vertex | 356.4 ms | **4.5 ms** |

In the first, the queue order is already topological, so Bellman–Ford makes a
single pass and wins. In the second, every vertex is settled by its expensive
direct edge and then re-relaxed as the cheap chain creeps forward, so it is
re-queued many times.

Note the second column: `AcyclicShortestPaths` costs the same on both, because it
cannot not. So reach for it when you want a bound you can rely on; Bellman–Ford
may well be quicker on a graph that suits it, and is the only choice if the graph
might have a cycle.


### Minimum spanning tree (Kruskal)

```scala
val mstEdges: Seq[Edge[Int, Double]] = MST.kruskal(undirectedGraph)
val totalWeight = mstEdges.map(_.attribute).sum
```

### Minimum spanning tree (Borůvka)

```scala
val mstEdges: Seq[Edge[Int, Double]] = MST.boruvka(undirectedGraph)
val totalWeight = mstEdges.map(_.attribute).sum
```

### Connected components

For an undirected graph, the components are the groups of mutually reachable vertices.

```scala
val result = ConnectedComponents.components[Int, Unit](undirectedGraph)

result.partition      // Set(Set(0, 1, 2), Set(3, 4)) — the components themselves
result.partition.size // 2 — the number of components
result.map(0)         // the component id of vertex 0
result.size           // 5 — the number of VERTICES, not components
result.connexions     // the discovery tree the search built on the way
```

**Read `partition`, not `map`.** The partition is a property of the graph. The ids are a
labelling, and although they happen not to vary here, that is an implementation detail rather
than a promise — they come from walking a `Set`.

Note the trap in the fourth line: `size` is inherited from `TraversalResult` and counts
**vertices**, as it does on every result type. The number of components is `partition.size`.

`connexions` is the only part that varies with adjacency order; pin a seed to settle it.

### Strongly connected components (Kosaraju)

For a *directed* graph, two vertices share a component when each is reachable from the other.
The result type is the same, and the advice above becomes a requirement rather than a preference.

```scala
val result = StronglyConnectedComponents.kosaraju[Int, Unit](directedGraph)

result.partition      // the components themselves — compare THIS between runs
result.partition.size // the number of components
result.map(0)         // the component id of vertex 0 — arbitrary, and it DOES vary
```

**Here the ids genuinely vary between runs.** They come from traversal order, which is shuffled,
so two correct runs can return the same decomposition under different labels — measured at two
distinct numberings over forty seeds, with one grouping throughout. Comparing `map` between runs
will report a difference that is not there.

Both results extend `AbstractComponentResult`, so one function can take either:

```scala
def componentCount(r: AbstractComponentResult[Int]): Int = r.partition.size
```

Before 1.15.0 it could not: connected components returned a rich result and strongly connected
components a bare `Map`, which was the wrong way round — the algorithm whose ids vary was the one
making every caller derive the trustworthy view by hand.

### Graph properties

```scala
graph.isCyclic          // Boolean
graph.numberOfSelfLoops // Int
graph.inDegree(v)       // Int — for an undirected graph, the same as degree
graph.outDegree(v)      // Int

// Undirected only. These are not declared for a DirectedGraph, so calling one
// on a digraph is a compile error rather than an exception.
graph.isBipartite       // Boolean
graph.isConnected       // Boolean
graph.degree(v)         // Int
graph.maxDegree         // Int
graph.meanDegree        // Double — equals 2*M/N
```

For a directed graph, use `ConnectedComponents` for weak connectivity,
`StronglyConnectedComponents.kosaraju` for strong, and `inDegree`/`outDegree`
in place of `degree`.

---

## Java API

Gryphon provides a complete Java façade in the `com.phasmidsoftware.gryphon.java`
package, giving Java students access to all major graph algorithms without
exposure to Scala typeclasses, `given`/`using`, or companion object syntax.

Its API documentation is published separately from the Scaladoc, at
<https://rchillyard.github.io/Gryphon/latest/javadoc/>. The Scaladoc covers the Scala
library only — Scaladoc does not process Java sources — so the façade does not appear
there.

### Building with Maven

Insert the following into the `<dependencies>` block of your pom.xml:

````xml
<dependency>
  <groupId>com.phasmidsoftware</groupId>
  <artifactId>gryphon_3</artifactId>
  <version>x.y.z</version>
</dependency>
````

The Java API is the primary interface for readers of DSAIPG and/or INFO6205 students at Northeastern University.

Like the Scala API, the façade does not promise a particular traversal order: `dfs` and
`bfs` may return a different — equally valid — answer each time. Where the order can
reach the result, each method has a second form taking a `java.util.Random`, which is
the Java equivalent of `given Random` and makes the answer reproducible. See
[Randomised iteration, and how to pin it](#randomised-iteration-and-how-to-pin-it).

### Core types

| Class | Description |
|---|---|
| `Edge<V>` | Immutable unweighted edge with `from()`, `to()`, `reverse()` |
| `WeightedEdge<V, E>` | Extends `Edge<V>` with a typed `attribute()` |
| `Graph<V>` | Mutable lazy-builder façade; directed or undirected |
| `Connectivity<V>` | Mutable Union-Find façade for disjoint-set operations |
| `ShortestPaths` | Dijkstra's algorithm |
| `MinimumSpanningTree` | Prim's, Kruskal's, and Borůvka's algorithms |
| `WeightedGraph.fromResource` | Loads a graph directly from a `.graph` resource file |
| `ConnectedComponents` | Connected components of undirected graphs |
| `TopologicalSort` | Topological sort of DAGs; `isDAG` predicate |
| `ShortestPaths.bellmanFord` | Shortest paths with negative weights; detects negative cycles |
| `ShortestPaths.acyclic` | Linear-time shortest paths in a DAG |
| `ShortestPaths.longestAcyclic` | Linear-time longest paths in a DAG |
| `ShortestPaths.aStar` | Shortest path to one goal, guided by a consistent heuristic |
| `ShortestPaths.dijkstraUntil` | Shortest path to the nearest vertex satisfying a predicate: Dijkstra, stopping early |
| `StronglyConnectedComponents` | Kosaraju's algorithm |

### Building a graph from a resource file

Java students can load a graph directly from a `.graph` classpath resource,
avoiding verbose `addEdge` calls in test code:

```java
// Option 1 — Integer vertices, Double weights
WeightedGraph<Integer, Double> g = WeightedGraph.undirectedFromResource("prim.graph");

// Option 3 — custom vertex and edge types
WeightedGraph<Building, TunnelProperties> tunnels = WeightedGraph.undirectedFromResource(
    "tunnels.graph", Building::parse, TunnelProperties::parse);
```

The `.graph` format uses `=` for undirected edges and `>` for directed edges;
`//` introduces a comment line.

### Building a graph

`Graph<V>` is mutable in the Java idiom. Create it with a factory method and
add edges one at a time:

```java
// Unweighted directed graph
Graph<String> g = Graph.directed();
g.addEdge("A", "B");
g.addEdge("B", "C");
g.addEdge("C", "A");

// Weighted undirected graph. Note WeightedGraph, not Graph: a plain Graph<V>
// accepts a WeightedEdge but keeps no weight, so the algorithms cannot use it.
WeightedGraph<Integer, Double> w = WeightedGraph.undirectedWeighted();
w.addEdge(new WeightedEdge<>(0, 1, 0.26));
w.addEdge(new WeightedEdge<>(0, 7, 0.16));
w.addEdge(new WeightedEdge<>(1, 7, 0.19));
```

### BFS and DFS

Both traversals return a came-from map — a `Map<V, V>` where each entry
`v → parent` records who discovered `v`. **The start vertex is absent**: it has no
predecessor. So are unreachable vertices. This is the same convention as the
Dijkstra SPT, the Prim MST and the Kosaraju SCC map.

"Who discovered `v`" is meant literally, and for DFS it is not the same as "whose child
`v` is in the search tree" — see the note below the DFS example.

```java
Graph<String> g = Graph.undirected();
g.addEdge("A", "B");
g.addEdge("B", "C");
g.addEdge("C", "D");

Map<String, String> bfsTree = g.bfs("A");
boolean reachable = bfsTree.containsKey("D");   // true
String parent     = bfsTree.get("C");           // "B"

// Reconstruct path from D back to A: walk until the key is absent.
List<String> path = new ArrayList<>();
String v = "D";
path.add(v);
while (bfsTree.containsKey(v)) {
    v = bfsTree.get(v);
    path.add(0, v);
}
// path == ["A", "B", "C", "D"]

Map<String, String> dfsCameFrom = g.dfs("A");
```

> **A came-from map is not a search tree.** It records, for each vertex, the vertex it
> was *first seen from*. For BFS that is also the vertex it was explored from, so the
> result is the BFS tree and walking it back gives a shortest path in edges. For DFS the
> two differ: a vertex can be seen early from one neighbour and explored later from
> somewhere deeper, and it is the deeper vertex that would be its parent in the DFS tree.
> On a graph whose start vertex is adjacent to every other, `dfs` returns a star, where
> the DFS tree is a path. Walking the map back still gives a genuine path to the start —
> just not the path the search took. See issue #144.

`dfs` explores only the component containing its start vertex. To cover the
whole graph, use `dfsAll`, which restarts from each undiscovered vertex so that the map
covers every component. One root per component is absent from the map, so the number of
absent vertices is the number of components. (This said "returns a depth-first *forest*"
until #145; by the above, it does not.)

```java
Graph<Integer> g = Graph.undirected();
g.addEdge(0, 1);
g.addEdge(2, 3);          // a second, disjoint component

g.dfs(0).size();          // 1 — only vertex 1, in the first component
g.dfsAll().size();        // 2 — both components, less one root each
```

To stop as soon as you reach a known target, use `bfsUntil`. The came-from map
then covers only what was discovered before stopping.

```java
Map<Integer, Integer> toGoal = g.bfsUntil(0, v -> v == 3);
```

It is named `bfsUntil` rather than being an overload of `bfs`, because a lambda
could not then be resolved against the `Function<V, Iterable<V>>` overload.

### Shortest paths (Dijkstra)

`ShortestPaths.dijkstra` returns a shortest-path tree (SPT) as a
`Map<V, WeightedEdge<V, Double>>`. Each entry `v → edge` records the cheapest
incoming edge to `v`. The start vertex is absent.

```java
WeightedGraph<Integer, Double> g = WeightedGraph.directedWeighted();
g.addEdge(new WeightedEdge<>(0, 1,  5.0));
g.addEdge(new WeightedEdge<>(0, 4,  9.0));
g.addEdge(new WeightedEdge<>(0, 7,  8.0));
g.addEdge(new WeightedEdge<>(4, 5,  4.0));
g.addEdge(new WeightedEdge<>(5, 2,  1.0));
// ... add remaining edges

// Option 1 — Double weights, no configuration needed
Map<Integer, WeightedEdge<Integer, Double>> spt = ShortestPaths.dijkstra(g, 0);

WeightedEdge<Integer, Double> edgeTo2 = spt.get(2);
System.out.println(edgeTo2.from());      // 5  (vertex 2 reached via vertex 5)
System.out.println(edgeTo2.attribute()); // 1.0 (the 5→2 edge weight)

// Reconstruct full path to vertex 2
List<Integer> path = new ArrayList<>();
int v = 2;
while (spt.containsKey(v)) {
    path.add(0, v);
    v = spt.get(v).from();
}
path.add(0, v); // add start vertex
// path == [0, 4, 5, 2]

// Option 3 — custom cost type: combine, zero, and comparator
Map<Integer, WeightedEdge<Integer, Double>> spt3 = ShortestPaths.dijkstra(
    g, 0,
    Double::sum,
    0.0,
    Comparator.naturalOrder());
```

### Shortest paths with negative weights (Bellman–Ford)

Dijkstra assumes no edge makes a path cheaper the further you go, so it is wrong
on negative weights. `ShortestPaths.bellmanFord` handles them. Where a negative
cycle is reachable from the source no shortest path exists — each lap round the
cycle is cheaper than the last — and the result is an empty `Optional`.

```java
WeightedGraph<Integer, Double> g = WeightedGraph.directedWeighted();
g.addEdge(new WeightedEdge<>(0, 1,  1.0));
g.addEdge(new WeightedEdge<>(1, 2, -2.0));
g.addEdge(new WeightedEdge<>(0, 2,  0.5));

Map<Integer, WeightedEdge<Integer, Double>> spt =
    ShortestPaths.bellmanFord(g, 0).orElseThrow();

spt.get(2).from();   // 1 — going via 1 costs −1.0, cheaper than the direct 0.5

// A negative cycle is reported rather than thrown:
g.addEdge(new WeightedEdge<>(2, 1, -1.0));
ShortestPaths.bellmanFord(g, 0);   // Optional.empty()
```

An Option 3 overload takes `combine`, `zero` and a `Comparator`, as Dijkstra's does.

### Shortest paths in a DAG

If the graph is acyclic, `ShortestPaths.acyclic` relaxes edges in topological
order, visiting each edge once. That is linear in the size of the graph whatever
its shape, and negative weights are safe, because a DAG has no cycle for them to
make cheaper. See "Choosing between them" below — linear is a guarantee, not
always a win.

```java
Map<Integer, WeightedEdge<Integer, Double>> spt = ShortestPaths.acyclic(dag, 0);
```

It throws `IllegalArgumentException` if the graph has a cycle; test first with
`TopologicalSort.isDAG(g)` if you are not sure.

**Longest paths are as cheap, in a DAG and only in a DAG.** `ShortestPaths.longestAcyclic`
is `acyclic` with the relaxation ordering reversed, which is how critical paths and dynamic
programmes such as knapsack are solved:

```java
Map<Integer, WeightedEdge<Integer, Double>> lpt = ShortestPaths.longestAcyclic(dag, 0);
```

For a custom attribute type, pass the custom `acyclic` overload a reversed comparator: the
comparator is the ordering relaxation keeps candidates by, and that is a documented contract
(#204).

```java
ShortestPaths.acyclic(dag, 0, Double::sum, 0.0, Comparator.<Double>naturalOrder().reversed());
```

### Graph properties and predicates

```java
Graph<Integer> g = Graph.undirected();
g.addEdge(0, 1);
g.addEdge(1, 2);
g.addEdge(2, 0);

g.order();              // 3 — the number of vertices, N
g.size();               // 3 — the number of edges, M
g.degree(0);            // 2
g.inDegree(0);          // 2 — same as degree, in an undirected graph
g.outDegree(0);         // 2
g.maxDegree();          // 2
g.meanDegree();         // 2.0, which is 2M/N
g.numberOfSelfLoops();  // 0

g.isCyclic();           // true
g.isConnected();        // true
g.isBipartite();        // false — a 3-cycle cannot be two-coloured
```

`order`, `size`, `numberOfSelfLoops` and `isCyclic` apply to both kinds of graph,
and `WeightedGraph` inherits all of them.

`inDegree` and `outDegree` apply to both as well. In an undirected graph every edge can be
traversed both ways, so the in-degree, the out-degree and the degree are the same number; in a
directed one they count arcs arriving and leaving, and a self-loop counts once towards each.

```java
Graph<Integer> d = Graph.directed();
d.addEdge(0, 1);
d.addEdge(0, 2);

d.outDegree(0);   // 2
d.inDegree(0);    // 0 — a source
d.inDegree(2);    // 1
```

Two groups do not apply to both:

- `degree`, `maxDegree` and `meanDegree` throw `GraphException` on a directed
  graph. A vertex of a digraph has an in-degree and an out-degree, not one
  degree — use those. `GraphException` is unchecked from 1.8.0, so Java callers
  can catch it; before that they could not, because the façade's methods do not
  declare it and javac rejects a `catch` for a checked exception the called
  method cannot throw.
- `isConnected` and `isBipartite` throw `GraphException` on a directed graph.
  Connectivity of a digraph has two meanings — weak (ignoring direction) and
  strong (every vertex reachable from every other) — and neither is assumed. Use
  `ConnectedComponents` for the first and `StronglyConnectedComponents.kosaraju`
  for the second. In Scala these are not declared on a directed graph at all, so
  the compiler rejects them; the façade checks at run time because Java cannot
  express that.

### Minimum spanning tree (Prim)

`MinimumSpanningTree.prim` returns the MST as a `Map<V, WeightedEdge<V, Double>>`
mapping each non-source vertex to its cheapest MST edge. The start vertex is absent.

```java
WeightedGraph<Integer, Double> g = WeightedGraph.undirectedWeighted();
g.addEdge(new WeightedEdge<>(0, 7, 0.16));
g.addEdge(new WeightedEdge<>(2, 3, 0.17));
// ... add remaining edges

// Option 1 — Double weights
Map<Integer, WeightedEdge<Integer, Double>> mst = MinimumSpanningTree.prim(g, 0);

double totalWeight = mst.values().stream()
    .mapToDouble(WeightedEdge::attribute)
    .sum(); // 1.81

List<WeightedEdge<Integer, Double>> mstEdges = new ArrayList<>(mst.values());
```

### Minimum spanning tree (Kruskal)

`MinimumSpanningTree.kruskal` returns the MST as a
`List<WeightedEdge<V, Double>>` in non-decreasing weight order.

```java
// Option 1 — Double weights
List<WeightedEdge<Integer, Double>> mst = MinimumSpanningTree.kruskal(g);

double totalWeight = mst.stream()
    .mapToDouble(WeightedEdge::attribute)
    .sum(); // 1.81

// Prim and Kruskal agree on total weight (graph has unique edge weights)
Map<Integer, WeightedEdge<Integer, Double>> primMst = MinimumSpanningTree.prim(g, 0);
double primTotal   = primMst.values().stream().mapToDouble(WeightedEdge::attribute).sum();
double kruskalTotal = mst.stream().mapToDouble(WeightedEdge::attribute).sum();
// primTotal == kruskalTotal == 1.81

// Option 3 — custom comparator
List<WeightedEdge<Integer, Double>> mst3 = MinimumSpanningTree.kruskal(
    g,
    Comparator.naturalOrder());
```
### Minimum spanning tree (Borůvka)

`MinimumSpanningTree.boruvka` returns the MST as a
`List<WeightedEdge<V, Double>>`. Unlike Kruskal, the list is not guaranteed
to be in weight-sorted order — edges are added round by round.

```java
// Option 1 — Double weights
List<WeightedEdge<Integer, Double>> mst = MinimumSpanningTree.boruvka(g);

double totalWeight = mst.stream()
    .mapToDouble(WeightedEdge::attribute)
    .sum(); // 1.81

// Option 3 — custom comparator
List<WeightedEdge<Integer, Double>> mst3 = MinimumSpanningTree.boruvka(
    g, Comparator.naturalOrder());
```

### Connected components

For an undirected graph. Three methods, and the choice between them is the point:

```java
Graph<String> g = Graph.undirected();
g.addEdge("a", "b"); g.addEdge("b", "c");
g.addEdge("d", "e");

// The components themselves — prefer this
Map<Integer, Set<String>> groups = ConnectedComponents.components(g);
// {0=[a, b, c], 1=[d, e]}

// How many
int n = ConnectedComponents.count(g); // 2

// Which component each vertex is in
Map<String, Integer> ids = ConnectedComponents.componentIds(g);
boolean together = ids.get("a").equals(ids.get("c")); // true
```

`componentIds` answers "are these two vertices connected?" in one lookup, which `components`
cannot do as directly. Use it for that, and `components` for everything else — **the grouping is
a property of the graph, the ids are a labelling.**

None of the three varies between runs, so none takes a `java.util.Random`. That is not true of
the directed case below, which is why they are worth reading together.

### Strongly connected components (Kosaraju)

`StronglyConnectedComponents.kosaraju` returns a `Map<V, Integer>` mapping
each vertex to an integer SCC id. Vertices sharing the same id are in the same SCC.

**The ids here are arbitrary and genuinely vary between runs**, unlike the undirected case
above — they come from traversal order, which is shuffled. Two correct runs can return the same
decomposition under different labels. `components` groups them for you; compare that, never the
ids.

```java
Graph<Integer> g = Graph.directed();
g.addEdge(0, 5); g.addEdge(0, 2); g.addEdge(0, 1);
g.addEdge(5, 2); g.addEdge(2, 6); g.addEdge(6, 0); // cycle: 0→5→2→6→0
g.addEdge(3, 6); g.addEdge(3, 5); g.addEdge(3, 4);
g.addEdge(6, 4); g.addEdge(1, 4); g.addEdge(3, 2);

// Raw result — vertex to SCC id
Map<Integer, Integer> sccs = StronglyConnectedComponents.kosaraju(g);
boolean sameComponent = sccs.get(0).equals(sccs.get(2)); // true (both in {0,2,5,6})

// Count SCCs
int numSccs = StronglyConnectedComponents.count(g); // 4

// Group vertices by SCC
Map<Integer, Set<Integer>> groups = StronglyConnectedComponents.components(g);
// One group will be {0, 2, 5, 6}; the others are {1}, {3}, {4}
```

### Connectivity (Union-Find)

`Connectivity<V>` wraps Gryphon's disjoint-set implementation in a mutable
Java-idiomatic API. Two implementations are available:

```java
// Weighted Quick Union — O(log n) per operation
Connectivity<String> c = Connectivity.createLazy("A", "B", "C", "D");

// Weighted Quick Union with path compression — amortised near-O(1)
Connectivity<String> optimized = Connectivity.createOptimized("A", "B", "C", "D");

c.connect("A", "B");
c.connect("C", "D");

c.isConnected("A", "B"); // true
c.isConnected("A", "C"); // false
c.size();                // 2 (two components)

// Add a new singleton
c.put("E");
c.size();                // 3
```

### Two-tier API

Every algorithm method in the Java façade is available in two forms:

- **Option 1** — sensible defaults, works out of the box. Edge weights are
  read from `WeightedEdge.attribute()` and treated as `Double`. No
  configuration required.

- **Option 3** — the caller supplies functional interfaces
  (`BinaryOperator`, `Comparator`) that control how costs are combined and
  compared. This mirrors the typeclass abstraction of the Scala engine
  and is suitable for non-`Double` weight types or custom orderings.
  Algorithms that only compare costs, such as Prim, Kruskal and Borůvka, take
  a `Comparator` alone; those that accumulate them, such as Dijkstra and
  Bellman–Ford, also take a combiner and its identity.

```java
// Option 1 — Dijkstra with Double weights
Map<Integer, WeightedEdge<Integer, Double>> spt =
    ShortestPaths.dijkstra(g, 0);

// Option 3 — Dijkstra with a custom combiner, identity and comparator
Map<Integer, WeightedEdge<Integer, Double>> spt3 =
    ShortestPaths.dijkstra(g, 0,
        Double::sum,
        0.0,
        Comparator.naturalOrder());
```

### Directionality constraints

| Algorithm | Graph type required |
|---|---|
| `Graph.bfs` / `Graph.dfs` / `Graph.dfsAll` / `Graph.bfsUntil` | either |
| `Graph.order` / `size` / `numberOfSelfLoops` | either |
| `Graph.inDegree` / `outDegree` | either |
| `Graph.isCyclic` | either |
| `Graph.isConnected` / `isBipartite` | undirected |
| `Graph.degree` / `maxDegree` / `meanDegree` | undirected |
| `ShortestPaths.dijkstra` | directed |
| `ShortestPaths.aStar` | directed |
| `ShortestPaths.dijkstraUntil` | directed |
| `ShortestPaths.bellmanFord` | directed |
| `ShortestPaths.acyclic`, `longestAcyclic` | directed, and acyclic |
| `MinimumSpanningTree.prim` | undirected |
| `MinimumSpanningTree.kruskal` | undirected |
| `MinimumSpanningTree.boruvka` | undirected |
| `StronglyConnectedComponents.kosaraju` | directed |

Calling an algorithm with the wrong graph type throws `IllegalStateException`
with a descriptive message. The exception is the degree family, which throws
`GraphException`: it is a property of the graph rather than an algorithm over
it, and the check happens in the Scala layer. `ShortestPaths.acyclic` throws
`IllegalArgumentException` if the graph is directed but has a cycle.

---

## Architecture

### The graph types

`Traversable` is the root: it knows how to reach a vertex's neighbours and nothing else — a
`VertexMap` is one, and has no idea whether an adjacency it holds is half of an undirected
edge or the whole of a directed one. `EdgeGraph` is where edges enter, which is why `size`
(the edge count) is declared there and not above it.

```mermaid
classDiagram
    class Traversable~V~ {
        <<trait>>
        +adjacentVertices(v) Iterator~V~
        +dfs(visitor)(v) Visitor
        +bfs(visitor)(v) Visitor
    }
    class Graph~V~ {
        <<trait>>
        +vertexMap VertexMap~V~
        +isCyclic Boolean
        +adjacentEdges(v) Seq~Edge~
    }
    class EdgeTraversable~V,E~ {
        <<trait>>
        +edges Iterator~Edge~
        +size Int
    }
    class EdgeGraph~V,E~ {
        <<trait>>
        +EdgeT type
        +addEdge(e) EdgeGraph
        +unbuild() EdgeList
        +inDegree(v) Int
        +outDegree(v) Int
    }
    class AbstractGraph~V~ {
        <<abstract>>
        +order Int
    }
    class AbstractAdjunctGraph~V,E,G~ {
        <<abstract>>
        +unit(vertexMap) G
    }
    class DirectedGraph~V,E~ {
        +topologicalOrder Either~Cycle~V~, Seq~V~~
        +reverse DirectedGraph
    }
    class UndirectedGraph~V,E~ {
        +isConnected Boolean
        +isBipartite Boolean
        +degree(v) Int
    }
    Traversable <|-- Graph
    Traversable <|-- EdgeTraversable
    Graph <|-- EdgeGraph
    EdgeTraversable <|-- EdgeGraph
    Graph <|-- AbstractGraph
    AbstractGraph <|-- AbstractAdjunctGraph
    EdgeGraph <|-- AbstractAdjunctGraph
    AbstractAdjunctGraph <|-- DirectedGraph
    AbstractAdjunctGraph <|-- UndirectedGraph
```

The asymmetry at the bottom is deliberate. `isConnected` and `isBipartite` are on
`UndirectedGraph` alone, because connectivity of a digraph is either weak or strong and this
library commits to neither; `topologicalOrder` is on `DirectedGraph` alone for the obvious
reason. Until 1.8.0 both pairs were declared on `Graph` and the wrong one threw
`UnsupportedOperationException` — a run-time failure where the compiler can decide.

### Unbuilding a graph

`EdgeGraph.unbuild` is the inverse of what `GraphBuilder` does, and `SerializableGraph.serialize`
renders the result in `GraphParser`'s own format, so `parse ∘ serialize` is the identity.

A graph is not a serializable description; it *becomes* one, and there are three it could
become — which is why `unbuild` is a conversion rather than `EdgeGraph` extending the trait.

```mermaid
classDiagram
    class SerializableGraph~V,E,Z~ {
        <<trait>>
        +triplets Seq~Triplet~
        +serialize(Parseable~Z~) String
    }
    class EdgeList~V,E,Z~ {
        attributed, edge objects
        +edges Seq~Edge~
    }
    class Triplets~V,E,Z~ {
        attributed, raw tuples
        +triplets Seq~Triplet~
    }
    class VertexPairList~V,Z~ {
        attributeless, raw tuples
        +pairs Seq~tuple~
        +parse(strings)$ Try
    }
    class Edges~V,E~ {
        <<trait>>
        +edges Seq~Edge~
    }
    class Pairs~V,Z~ {
        <<trait>>
        +pairs Seq~tuple~
    }
    SerializableGraph <|-- EdgeList
    SerializableGraph <|-- Triplets
    SerializableGraph <|-- VertexPairList
    Edges <|-- EdgeList
    Pairs <|-- Edges
    Pairs <|-- VertexPairList
```

The shapes vary in two ways: whether they carry an edge attribute, and whether they hold edge
objects or raw tuples. That is four possibilities and only three types, because the fourth —
edge objects whose attributes are then discarded — is a wrapper nobody needs.

|  | edge objects | raw tuples |
|---|---|---|
| **attributed** | `EdgeList` | `Triplets` |
| **attributeless** | *(empty)* | `VertexPairList` |

Until 1.13.0 that cell appeared occupied, by a `ProtoConnexions` that turned out to be
`VertexPairList` written a second time — same field, same `triplets` body. All three converge
on `triplets`, which is why `serialize` needs no per-shape code.

### What a traversal returns

`TraversalResult` has two branches, and which one an algorithm produces says something about
its answer.

```mermaid
classDiagram
    class TraversalResult~V,T~ {
        <<trait>>
        +keySet Set~V~
        +vertexTraverse(v) Option~T~
        +edgeTraverse(x) T
    }
    class AbstractVertexTraversalResult~V,T~ {
        <<abstract>>
        keyed by vertex
    }
    class AbstractEdgeTraversalResult~T~ {
        <<abstract>>
        keyed by position, extends Seq
    }
    class VertexTraversalResult~V,T~ {
        Prim, Dijkstra, Bellman-Ford, acyclic
    }
    class Connexions~V,E~ {
        a discovery tree
    }
    class TopologicalSort~V~ {
        vertex to its position
    }
    class AbstractComponentResult~V~ {
        <<abstract>>
        vertex to its component id
        +partition Set~Set~V~~
    }
    class ConnectedResult~V,E~ {
        weak connectivity
        ids do not vary
    }
    class SCCResult~V~ {
        strong connectivity
        ids DO vary
    }
    class EdgeTraversalResult~V,E,T~ {
        positional results
    }
    class KeyedResult~T~ {
        <<trait>>
        +Key type member
        spans both branches
    }
    class MSTResult~V,E~ {
        <<trait>>
        +edges Seq~Edge~
        +totalWeight E
    }
    class MSTParentMap~V,E~ {
        Prim: vertex to its edge
    }
    class MSTEdgeList~V,E~ {
        Kruskal, Boruvka: in order
    }
    KeyedResult <|-- TraversalResult
    KeyedResult <|-- MSTResult
    MSTResult <|.. MSTParentMap
    MSTResult <|.. MSTEdgeList
    AbstractVertexTraversalResult <|-- MSTParentMap
    AbstractEdgeTraversalResult <|-- MSTEdgeList
    TraversalResult <|-- AbstractVertexTraversalResult
    TraversalResult <|-- AbstractEdgeTraversalResult
    AbstractVertexTraversalResult <|-- VertexTraversalResult
    AbstractVertexTraversalResult <|-- Connexions
    AbstractVertexTraversalResult <|-- TopologicalSort
    AbstractVertexTraversalResult <|-- AbstractComponentResult
    AbstractComponentResult <|-- ConnectedResult
    AbstractComponentResult <|-- SCCResult
    AbstractEdgeTraversalResult <|-- EdgeTraversalResult
    ConnectedResult --> Connexions : carries
```

A parent map is vertex-keyed: ask it about a vertex and it tells you the edge you arrived by.
An MST from Kruskal or Borůvka is not that — it is an edge list in order of addition,
positional, with no meaningful vertex key, and an order that means something (ascending weight
for Kruskal, round order for Borůvka). Before 1.13.0 those two returned a bare
`Seq[Edge[V, E]]` while Prim returned a `TraversalResult`, so no caller could write one
function over "an MST result". The edge-keyed branch extends `Seq`, so `map`, `exists`, `head`
and `sorted` work on it as before.

Connected components was the last algorithm outside this scheme. Until 1.14.0 it returned the
tuple `(Connexions[V, E], Map[V, Int])` — half first-class and half a bare `Map`, and the bare
half was the one callers used. It now returns `ConnectedResult`, which is vertex-keyed like
`TopologicalSort` and carries the discovery tree as a field.

`AbstractComponentResult` is the branch both component algorithms return, and it offers
`partition: Set[Set[V]]` — the components themselves.

The MST algorithms are the other case, and they needed a different answer. Prim's result is
keyed by **vertex** and Kruskal's by **position**, so `TraversalResult`'s key parameter is filled
differently and no function could take both. Normalising to one representation would have
discarded something real — Prim's parent map, or Kruskal's ascending-weight order.

So `MSTResult` shares a **view** rather than a representation: `edges` and `totalWeight`, with
`MSTParentMap` and `MSTEdgeList` keeping their own shapes underneath. It hangs off `KeyedResult`,
which carries the key as a type **member** rather than a parameter — which is precisely what lets
a supertype span both branches. `MSTResult` is therefore a *sibling* of `TraversalResult`, not a
subtype of it; making it a subtype would mean taking the key out of `TraversalResult`'s
parameters altogether, across 61 use sites, which is a separate question.
 Prefer it to
the id map when comparing runs: the ids do not vary either, but only because they are handed out
by walking a `Set`, which is an implementation detail rather than a promise. The partition is a
property of the graph. Note that `size` is inherited and counts **vertices**, as on every
`TraversalResult`; the number of components is `partition.size`.

### How an algorithm is expressed

The results above say what comes back. This says how the algorithms themselves are put
together — a hierarchy that only became one in 1.15.0, when A\* and the MST abstraction
each needed a place to stand.

```mermaid
classDiagram
    class GraphTraversal~V,E,R~ {
        <<trait>>
        +run(graph)(start) TraversalResult
    }
    class UnweightedTraversal~V,T~ {
        <<abstract>>
        frontier chosen by the engine
        +search(start, visitor)
    }
    class WeightedTraversal~V,E,R~ {
        <<abstract>>
        IndexedPrioQueue frontier
        +edgeCost(acc, e, v) E
        +filterEdge(e) Option~R~
        +priority(g, v) E
        +isGoal(v) Boolean
        +runDirect(graph)(start) TraversalResult
    }
    class CumulativeDirectedTraversal~V,E~ {
        <<abstract>>
        cumulative cost, directed edges
    }
    class DFSTraversal~V,T~ {
        Traversal.dfs
    }
    class BFSTraversal~V,T~ {
        Traversal.bfs
    }
    class DijkstraTraversal~V,E~ {
        order by g
    }
    class AStarTraversal~V,E~ {
        order by g + h(v)
        stops at goal
    }
    class PrimTraversal~V,E~ {
        edge weight, not cumulative
    }
    GraphTraversal <|-- UnweightedTraversal
    GraphTraversal <|-- WeightedTraversal
    UnweightedTraversal <|-- DFSTraversal
    UnweightedTraversal <|-- BFSTraversal
    WeightedTraversal <|-- CumulativeDirectedTraversal
    WeightedTraversal <|-- PrimTraversal
    CumulativeDirectedTraversal <|-- DijkstraTraversal
    CumulativeDirectedTraversal <|-- AStarTraversal
```

Two things are worth reading off it.

**A\* differs from Dijkstra in exactly two members.** `priority` and `isGoal` are
seams on `WeightedTraversal` precisely so that it can: the priority becomes `g + h(v)` while
the frontier element still carries the true `g`, and the goal stops the search once that
vertex is settled. Everything else — neighbours, cost updates, the frontier, the
predecessor and best-cost tables — is shared and untouched. `CumulativeDirectedTraversal` holds the
members Dijkstra and A\* share *of necessity* rather than by coincidence.

**`run` numbers the vertices; `runDirect` does not** ([#235](https://github.com/rchillyard/Gryphon/issues/235)).
`run` works on the numbers `0` to `n - 1` that the graph assigns its vertices once, lazily, so the
frontier, the visited set and the best-cost table are arrays, whatever the vertex type. `runDirect`
keys the same traversal by the vertices themselves, in hash tables. Both give a valid result;
for a fixed seed, ties may be broken differently.

**Prim sits beside them, not under them**, because its frontier priority is the edge weight
rather than a cumulative cost. That one method is the whole difference, and it is why Prim
produces a minimum spanning tree where Dijkstra produces a shortest-path tree.

Separately, the three MST algorithms are also values, which is a different axis — they share
a result type (`MSTResult`, above) and a function type:

```mermaid
classDiagram
    class MSTAlgorithm~V,E~ {
        <<abstract>>
        +apply(graph)(using Random) MSTResult
    }
    class KruskalAlgorithm~V,E~ {
        sorts the edge list
        invariant
    }
    class BoruvkaAlgorithm~V,E~ {
        cheapest edge per component
        invariant
    }
    class PrimAlgorithm~V,E~ {
        +start V
        walks adjacencies
        VARIES with the seed
    }
    MSTAlgorithm <|-- KruskalAlgorithm
    MSTAlgorithm <|-- BoruvkaAlgorithm
    MSTAlgorithm <|-- PrimAlgorithm
```

Prim needs a start vertex and the other two do not, so there is no single function type that
fits all three — until the start becomes *configuration*. `PrimAlgorithm` is an MST algorithm
**rooted at a vertex** and says so in its constructor; the others are not rooted, and their
signatures no longer pretend to take something they ignore. What is left, "apply me to a graph
and give me a spanning tree", is genuinely common, so it is the one abstract method (#179).

### Packages

Gryphon is structured in five layers:

```
com.phasmidsoftware.gryphon
  .core       — Graph, VertexMap, Vertex, Edge, Adjacency, Connexion,
                Connected, Traversable, EdgeTraversable
  .adjunct    — DirectedGraph, UndirectedGraph, DirectedEdge,
                UndirectedEdge, Connectivity,
  .builder    — GraphBuilder
  .traverse   — ConnectedComponents, Kosaraju, TopologicalSort,
                ShortestPaths, MST, AcyclicShortestPaths, BellmanFord,
                Kruskal, Boruvka, TraversalResult, Connexions
  .parse      — GraphParser, BaseParser, Parseable
  .java       — Graph, Edge, WeightedEdge, Connectivity,
                ShortestPaths, MinimumSpanningTree,
                StronglyConnectedComponents, ConnectedComponents,
                TopologicalSort, JavaFacadeBridge
```

The traversal engine lives in the separate
[Visitor](https://github.com/rchillyard/Visitor) library, which provides
the five orthogonal typeclasses that drive all traversals:
`Evaluable[V, R]`, `Neighbours[H, V]`, `VisitedSet[V]`,
`Frontier[F[_]]`, and `Visitor[V, E, J]` — the last generic in its journal's
element type `E`, so a visitor recording bare nodes is as much a `Visitor` as one
recording `(node, result)` pairs.

---

## Design Principles

- **Scala 3 throughout** — typeclasses with `given`/`using`, `enum`, type aliases,
  context bounds, and clean separation of concerns.
- **Purely functional results** — all algorithms return immutable result types;
  any internal mutable state is strictly local to the algorithm.
- **Consistent type parameter ordering** — `V` (vertex type) always precedes
  `E` (edge attribute type) throughout the API.
- **`E: {Monoid, Ordering}`** — edge weight constraints use Visitor's `Monoid`
  rather than `Numeric`, keeping the constraint as light as possible.
- **No default implementations** — abstract methods on `Graph[V]` are always
  abstract, forcing each graph type to provide a correct concrete implementation.
- **Java API hides all Scala-isms** — no `Option`, typeclasses, `given`/`using`,
  or companion object syntax visible to Java callers.

### Randomised iteration, and how to pin it

**`dfs`, `bfs` and the algorithms built on them do not promise a particular order, and
never have.** A graph's adjacencies are a set, not a list; which neighbour you visit
first is not part of the problem statement, so it is not part of the answer. Gryphon
iterates adjacencies in a shuffled order to keep that honest.

Two runs can therefore give two different results, and both are correct. What varies is
**which** of several equally valid answers you get: a topological order is still a
topological order, a came-from map still reaches every vertex that is reachable, a
minimum spanning tree still has minimum weight. Nothing varies that the algorithm's
specification pins down.

Shuffling is what keeps that promise enforceable in both directions. An algorithm that
quietly depends on insertion order has a bug nobody has noticed yet; with a fixed order
it produces correct-looking output that happens to rely on the sequence your edges went
in, and the dependence surfaces later on somebody else's data. Here it surfaces
immediately, as a test that will not sit still.

If you need a single answer rather than a valid one — comparing two runs, writing a
test, reproducing a figure — pin a seed. That is what the next section is for.

#### Pinning a seed

Every traversal and adjacency method takes a `using Random`, defaulted to `Random()`.
With nothing in scope, each call builds a fresh, unseeded generator:

```scala
graph.dfs(visitor)(0)          // fresh Random() — may differ between calls
```

Supply a generator and the order becomes reproducible:

```scala
given Random = Random(42)
graph.dfs(visitor)(0)          // same answer every time, for this seed
```

One `given` covers everything lexically below it, which is what makes a whole
computation reproducible rather than just one step of it.

**"Every traversal" became true in 1.14.0, and has one standing exception.** Until then
four methods consulted adjacency order without declaring a `Random` —
`TopologicalSort.sort`, `Traversable.filteredAdjacentVertices`,
`ShortestPaths.bellmanFord` and `ShortestPaths.acyclic`/`longestAcyclic`. Each
fell to the default declared on the method it called, so a fresh generator was built per
vertex and thrown away, and a seed pinned at the call site reached none of them. Nothing
they returned was wrong; what could not be done was repeat it. The first three now take a
generator (#131, #153, #154).

**`AcyclicShortestPaths` does not, and that is the exception.** Its relaxation order is
`DirectedGraph.topologicalOrder`, a memoized `lazy val`, and a `val` takes no `using`
clause — so the order that decides its answer cannot be seeded, while the order that
could be seeded decides nothing. Its results are therefore stable per graph instance and
arbitrary across instances — so the order parameter below is what pins them.

**Since 1.15.0 they can be pinned, by a different route (#158).** `acyclic` and
`longestAcyclic` have overloads taking the topological order itself:

```scala
given Random = Random(42)
ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag))
```

`TopologicalSort.sort` *is* seedable, so the whole result becomes a function of arguments
the caller controls. The supplied order is validated (O(V+E), against an algorithm already
O(V+E)): one that is not topological throws rather than quietly returning a wrong answer.

**There is no `.get` here since 1.16.0 (#188).** Until then the example read
`TopologicalSort.sort(dag).get`, and that `.get` was a recorded wart: conspicuous on an API
whose point is doing the careful thing, and throwing an empty `NoSuchElementException` on the
one graph whose failure most needs explaining. #188 ruled out making the parameter an
`Option[Seq[V]]`, and rightly — `sort` returned `None` to mean *this graph has a cycle*, so an
`Option` parameter would have needed a second meaning for `None`, "use the cached order", and a
cyclic graph would have stopped reporting its cycle where the caller asked about it.

That objection is about `Option`, not about passing the result through. `Left(cycle)` cannot be
read as a default: it carries the reason. So since #193 made `sort` return an `Either`, the
overload takes that result directly and a `Left` becomes the same `IllegalArgumentException` the
two-argument form throws, naming the cycle.

**They take a `Random` as well, which 1.14.0 said they never would (#184).** The order
parameter fixes the order of *vertices*; the order of *edges within* a vertex decides which
of two **parallel** equal-cost edges is recorded. That was believed impossible because
parallel edges were believed unbuildable — a misreading of #57, which is about triplet
orientation. `fromTriplets` builds them happily, and with the topological order held fixed
the predecessor still varied **two ways over two hundred calls**. The old "forty seeds, one
result" measurement used a diamond, which has no parallel edges and so could not have
varied. The order-taking overloads therefore *require* the generator rather than defaulting
it: a form whose purpose is reproducibility should not fall back on a generator its caller
cannot reach.

#### The two container iterators

`Bag` and `Unordered` each expose both, and the distinction is load-bearing:

| | order | takes a `Random` |
|---|---|---|
| `iterator` | insertion order, deterministic | no — it is the `IterableOnce` iterator and *cannot* |
| `randomIterator` | shuffled | yes, always the caller's |

`randomIterator` is the only shuffled iteration in the library. Before 1.10.0 `iterator`
itself shuffled, drawing on a process-global generator, which made the order
unreproducible by construction — a seed at the call site could not reach it. Separating
the two also took `size`, `isEmpty` and `contains` off the PRNG, which they had no
business touching.

#### From Java

Java cannot write a `given`, but it can pass an argument. The order-sensitive façade
methods come in pairs:

```java
Map<Integer, Integer> any  = g.dfs(0);                        // a valid order
Map<Integer, Integer> same = g.dfs(0, new java.util.Random(42)); // this one, every time
```

The second is the exact equivalent of `given Random = Random(42)`. It takes a
generator rather than a seed so that one generator can span several calls — sharing it
across a sequence of traversals makes the whole computation reproducible, which a
per-call seed could not express.

The pairs exist on `dfs`, `bfs`, `dfsAll`, `bfsUntil`, `dijkstra`, `prim`, `kosaraju`,
`bellmanFord` (1.14.0), and — since 1.15.0 — `aStar` and `acyclic`/`longestAcyclic`.
Kruskal and Borůvka need no generator: they consult `graph.edges` and never an adjacency
iterator, and `ConnectedComponents.componentIds` assigns ids by walking the vertex set,
which is not shuffled.

`bellmanFord` was added late, by correcting a claim this section used to make: that
relaxation-based algorithms relax over all edges and so could not be affected by
adjacency order. True of the *costs*, false of the *predecessors* — Bellman–Ford is
queue-based, so adjacency order decides which vertices are dequeued first and hence which
of several equal-cost paths is reported, exactly as for Dijkstra.

#### Does my result vary? A table

Every public method carries an `@note Result:` line saying whether its answer can differ
between calls. The three categories, with the whole API placed in them. **Each entry was
measured, not reasoned about** — see the note after the table.

| | methods |
|---|---|
| **Invariant** — same answer always | `order`, `size`, `edges`, `adjacencies`, `get`, `degree`, `inDegree`, `outDegree`, `maxDegree`, `meanDegree`, `numberOfSelfLoops`, `unbuild`, `isCyclic`, `isConnected`, `isBipartite`, `isDAG`, **`MST.kruskal`**, **`MST.boruvka`**, `ConnectedResult.partition`, `ConnectedResult.map`, `SCCResult.partition` |
| **Varies — a seed pins it** | `adjacentVertices`, `filteredAdjacentVertices`, `filteredAdjacencies`, `adjacentEdges`, `dfs`, `dfsAll`, `bfs`, `vertexMappedTraversalDfs`/`Bfs`, `getConnexions`, `MST.prim`, `ShortestPaths.dijkstra`, `ShortestPaths.dijkstraUntil`, `ShortestPaths.aStar`, `ShortestPaths.bellmanFord`, `StronglyConnectedComponents.kosaraju` (its `map`, not its `partition`), `TopologicalSort.sort`, `ConnectedResult.connexions` |
| **Varies — a seed pins only half of it** | `ShortestPaths.acyclic`/`longestAcyclic`. Two orders decide the answer and they need separate handles: pass a **topological order** and a **`Random`**, and the result is fully determined |
| **Varies — and no seed reaches it** | `DirectedGraph.topologicalOrder` itself, and the Java façade's `TopologicalSort.sort`, both of which read the memoized `lazy val` |

The last category exists because a memoized `lazy val` takes no `using` clause. Those two are
stable for one graph object and arbitrary across graph objects and across runs.

The one above it was that category until 1.15.0. `acyclic` escaped it in two steps, and the
second was a correction rather than a feature: #158 gave it the topological order as a
parameter, and #184 found that the edge order *within* a vertex decides something too — which
the library had asserted for three releases that it could not.

Two entries are worth dwelling on, because the obvious guess is wrong in both directions.

**Kruskal and Borůvka are invariant even when every edge weight is tied.** They sort the edge
list, which is not shuffled, and never touch an adjacency iterator. Prim, which does walk
adjacencies, varies. So "MST algorithm" does not predict the answer; what the algorithm reads
does.

**`Kosaraju` varies in its numbering but not in its grouping.** Which vertices share a component
is a property of the graph; the integers labelling those components come from traversal order.
Compare `groupBy` of the result, never the ids.

> **On "measured".** Every line in this table was checked by running the method across forty
> seeds and comparing results, on fixtures chosen so that variation *could* show — tied weights
> for the MST algorithms, a DAG of singleton components for Kosaraju, a diamond with two
> equal-cost paths for the shortest-path family. This matters because the subject has produced
> several confident and wrong statements, every one from reading signatures instead of following
> calls. A method that takes a `Random` is not thereby variable, and one that takes none is not
> thereby invariant.

#### Pinning the acyclic shortest paths takes two handles, not one

**Through 1.14.0 these could not be pinned at all**, and this section argued at length
that they never would be. Both halves of that argument needed correcting.

`acyclic` and `longestAcyclic` take their relaxation order from the graph's memoized
topological order, computed on first use and reused. That part was right: repeated calls
on **one graph object** agree, a **rebuilt or re-parsed** graph may memoize a different
valid order and report a different — equally short — path, and across **runs** it is
arbitrary.

**#158 made the order a parameter**, which is the honest fix: the order is what decides
the answer, so the order is what you pass.

```scala
given Random = Random(42)
ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag))
```

`TopologicalSort.sort` *is* seedable. The supplied order is validated — not topological,
and it throws rather than quietly returning a wrong answer, which it otherwise would,
since the relaxation would read a vertex before its predecessors were final.

**#184 found that was not sufficient**, and that this section's reasoning was wrong in its
premise. The argument ran: the only other order a generator could reach is the order a
vertex's outgoing edges are relaxed in; two edges compete only as parallel edges to one
target at equal cost; and the builder refuses to build those. **It does not.**
`fromTriplets` builds parallel edges happily — #57, which was cited for this, is about
triplet *orientation*, not parallel edges. With the topological order held fixed, the
recorded predecessor still varied **two ways over two hundred calls**.

So these methods take a `Random` as well. The order-taking overloads **require** it rather
than defaulting it: a form whose whole purpose is reproducibility should not fall back on a
generator its caller cannot reach.

> **How the original claim survived three releases.** It was measured — on a diamond with
> two equal-cost paths, forty seeds, one result. A diamond has no parallel edges, so it
> could not have varied whatever the seed. With plain `Double` the variation is invisible
> anyway, parallel equal-cost edges being equal objects; it takes a cost type whose
> `Ordering` ignores a field to see it at all. **A fixture incapable of varying proves
> nothing**, and that is the trap this README's own table warns about two sections above —
> while naming the diamond as one of its good fixtures.

The Java façade's `acyclicShortestPaths*` gain the generator pair accordingly, and leave the
third column. `TopologicalSort.sort` on the Java side stays there: it reads the memoized
order rather than running the algorithm (#139), so a Java caller can reuse an order but
cannot yet generate a fresh reproducible one. Scala can.

A Scala caller doing their own sort is not affected: `TopologicalSort.sort(graph)` with a
`given Random` in scope is uncached and settled entirely by the seed.

> Before 1.13.0 the façade pinned `Random(0)` internally and never varied. That was
> reproducible, but it told Java users something false — that `dfs` and `bfs` return a
> particular order — and left them no way to ask for a different one.

---

## Testing

The library has 794 tests covering all algorithms, graph properties, and
edge cases including:
- Disconnected graphs and forests
- Negative edge weights (Bellman–Ford, AcyclicShortestPaths)
- Negative cycle detection
- Self-loops
- Agreement between Bellman–Ford and Dijkstra on non-negative graphs
- Agreement between Prim, Kruskal, and Borůvka on MST weight
- Round trips: parse, build, unbuild, serialize, parse, asserted in both directions
- Reproducibility under a supplied seed, and variation without one — each such test
  also asserts that its graph is *capable* of varying, since a fixture that cannot
  would let the reproducibility assertion pass while testing nothing
- Integration tests on the Northeastern University tunnel network (80 buildings, 79 edges, $6,648,954)

`sbt test` runs all of these, in under ten seconds.

### The scale suite: `sbt Scale/test`

A second configuration, with its own sources in `src/it/scala`, runs against four generated
1000-vertex graphs — sparse and dense, undirected and acyclic-directed, 7,000 and 30,000 edges.
They are separate from `sbt test` because they are slow: parsing the dense fixtures alone costs
a couple of seconds, and `MST.prim` takes minutes on the dense graph (issue #164).

It exists for two reasons.

**To check correctness at a size nothing else reaches.** The next largest graph in the repository
is the tunnel network at 79 edges. The scale specs assert *properties* rather than expected
values — a spanning tree has `V-1` edges, every arc runs forwards in the topological order — and
cross-check algorithms against each other: three MST implementations must agree on the total
weight, three shortest-path implementations on the distances. Agreement between implementations
sharing no code is far better evidence at this size than any value written down by hand, and it
is immune to the fact that most of these results legitimately vary between runs.

**To make performance claims reproducible.** This README has quoted timings since 1.9.0 against
a 1491-vertex DAG that was never committed, so those figures cannot be re-derived or challenged
by anyone, including whoever wrote them. The timing spec prints its numbers rather than asserting
them — a hard performance bound is flaky on shared CI hardware — so the figures can be checked on
demand against fixtures that are actually in the repository. The generator and its seeds are in
`src/it/resources/scale/README.md`, so the graphs can be rebuilt or extended.

Reading the timing output, the ratios matter more than the absolutes: dense has 4.3 times the
edges of sparse, so an algorithm linear in edges should take a little over four times as long.
`MST.prim` takes 24 times as long. That is how #164 was found.
- Java API tests for all major algorithms

```bash
sbt test
```

---

## Versioning

| Version | Changes                                                                            |
|---|------------------------------------------------------------------------------------|
| 1.0.0 | Initial release                                                                    |
| 1.1.0 | First update post-release                                                          |
| 1.2.0 | Rename UnionFind→Connectivity; F-bounded DisjointSet; ConnectivityOptimized        |
| 1.2.1 | Java façade: Edge, WeightedEdge, Graph, GraphTraversal, Connectivity               |
| 1.2.2 | Java façade: ShortestPaths (Dijkstra), MinimumSpanningTree (Prim)                  |
| 1.2.3 | Java façade: MinimumSpanningTree (Kruskal), StronglyConnectedComponents (Kosaraju) |
| 1.3.0 | Added WeightedGraph                                                                |
| 1.4.0 | All BFS/DFS now use Visitor.traverse                                               |
| 1.5.0 | Borůvka MST; symmetric UndirectedEdge.equals/hashCode; Java façade: MinimumSpanningTree (Borůvka) |
| 1.5.1 | GraphBuilder (Scala); WeightedGraph.fromResource (Java); Graph/WeightedGraph resource-load constructors |
| 1.5.2 | Borůvka.mst returns Seq[Edge[V,E]] like Kruskal; Borůvka deduplication bug fix; tunnel integration tests |
| 1.5.3 | Refactoring: Connectivity is now a trait with factory methods; Java façade updates |
| 1.6.0 | Scala 3.9.0, Visitor 1.7.0, Flog 1.1.0; Borůvka refactoring. First published release since 1.5.1, so it also brings the 1.5.2 and 1.5.3 changes to Central |
| 1.7.0 | Java API for the rest of the Scala library: Bellman–Ford, acyclic shortest paths, graph properties and predicates, `dfsAll` and `bfsUntil`. Two bug fixes: an isolated vertex added with `addVertex` no longer vanishes when the graph is materialised, and `dfsAll` no longer revisits vertices. One `GraphException`: `util.GraphException` is now a deprecated type alias for `core.GraphException`, and the unusable `core.DAG` trait is removed (both **binary-incompatible** — see the notes below). Build and release standardisation: `-Werror`, the PVP version scheme, MiMa binary-compatibility checking, and logback-classic moved to Test scope (it is no longer pulled in by Gryphon's users) |
| 1.8.0 | `GraphException` is now unchecked, so Java callers can catch it; `addEdge` accepts only the kind of edge its graph admits; `prim` and `dijkstra` require an undirected and a directed graph respectively; `isConnected` and `isBipartite` are undirected-only; `inDegree`/`outDegree` added; the Java façade's `Connectivity.create` is renamed `createLazy`; type classes moved to `cats.kernel.Monoid`, adding a `cats-kernel` dependency, and the unused `util.HasZero` is removed; Javadoc published for the Java façade. **Breaking** — see "Migrating from 1.x" below |
| 1.8.1 | Bug fix: `UndirectedGraph.unit` built a `DirectedGraph`, so `undirectedGraph.addVertex(v)` returned a directed graph. Present in every earlier version. Binary compatible with 1.8.0 |
| 1.9.0 | `N` and `M` become `order` and `size` — the standard graph-theory terms, and the names the Java façade already used; the old names remain as deprecated aliases, so calling code still compiles. `size` moves to `EdgeTraversable`, where edges are known, and `VertexMap`'s mutable `edgeCount` is deleted. The traversals carry their working state immutably: with those two, no mutable state remains in the permanent structure of a graph. `DirectedGraph` and `UndirectedGraph` share a new `AbstractAdjunctGraph` base, and `unit` and `triplesToTryGraph` return the concrete graph type rather than `Graph[V]`. Removed: `RelaxableVertex` with its factory and alias, superseded in 0.2.5; `Traversable.bfse`, a stub that returned its own argument; and the unreferenced package-private `java.GraphTraversal`. `TopologicalSort.sort` was quadratic and is now linear — 127ms to 5.6ms on a 1500-vertex DAG — which also makes `AcyclicShortestPaths` some 48 times faster, since the sort was all of its cost. **Breaking** — see "Migrating from 1.8" below |
| 1.10.0 | Moves to [Visitor 1.8.0](https://github.com/rchillyard/Visitor/releases/tag/V1.8.0) and **generalises the traversal entry points over the journal's element type**: `dfs`, `bfs` and `dfsAll` on `Traversable`, `Graph`, `AbstractGraph` and `VertexMap` now take `Visitor[V, E, J]` for any element type `E`, in place of a form that fixed the journal to `(V, Option[R])`. They also drop their `using Evaluable[V, R]`, which had become dead — Visitor's engine no longer asks for one, since a visitor carries its own. The practical gain is that Visitor's `SimpleVisitor` (bare nodes, no `Evaluable`, no pair allocated per visit) and `ParentedVisitor` (which can see the node a vertex was reached from) now work through every Gryphon traversal entry point; previously the signature rejected them. Both `Monoid as _` import exclusions are gone, Visitor 1.8.0 having removed `core.Monoid`. **Breaking**: dropping the `Evaluable` parameter changes the erased signature of 27 methods — callers passing it explicitly should remove it; callers relying on the implicit need no change beyond recompiling |
| 1.11.0 | **Randomised iteration is now reproducible.** Gryphon shuffles iteration deliberately, so that algorithms are not accidentally sensitive to insertion order, but there were two sources of randomness and they disagreed about where the generator came from: `VertexMap.randomAdjacencies` took the caller's, while `Bag.iterator` picked up an ambient, process-global, unseeded `Bag.random`, ignoring any `Random` in scope. A seed pinned at a call site therefore did real work on one path and nothing at all on the other. `Bag.iterator` now returns insertion order — it is also the `IterableOnce` iterator, so it cannot take a generator — and shuffling moves to the new `Bag.randomIterator(using Random)`, mirrored on `Unordered`. `filteredAdjacencies` takes `using Random` and uses it, so both adjacency paths draw from the same place, and `Bag.random` is deleted. A caller's `given Random` always wins over the parameter default, which is the whole difference from the ambient value. `getConnexions` and `Connexions.create` take a `Random` too, without which they could not forward one and a pinned seed stopped at their signatures. Four pieces of API that nothing used are retired in the same release: `TraversalResult.edgeTraverse` moves to the edge-keyed branch, so the vertex-keyed one no longer carries a method whose only behaviour was to throw; `EdgeList` and `VertexPairList`, each of whose single consumer did nothing but unwrap it, move to the test tree, taking `VertexMap.createFromVertexPairList` with them and simplifying `addEdges` to take a plain `Seq`. **An attributeless connection is no longer admitted into an attributed graph.** A `VertexPair` — a connection carrying nothing — is all a graph needs unless its edges have an attribute such as a weight, but both graph flavours used to accept one into a graph whose edge type was, say, `Double`, and then lie about the type: the directed side cast an `OrderedEdge` to `DirectedEdge[V, E]`, and the undirected side put `None` in a field typed `E`. Reading `.attribute` on such an edge threw `ClassCastException`, at a use site far from the construction that caused it. The new `AbsentAttribute` type class decides whether `E` has a value meaning "no attribute" — `Unit` does, and it is `()` — and `triplesToTryGraph` now returns a `Failure` naming the offending triplet instead. A graph can therefore no longer mix attributed and attributeless edges. The unweighted traversals are also collapsed into one implementation: Gryphon had two APIs for a single operation — run a DFS or BFS, map each visited vertex, return a `TraversalResult` — one carried by `Traversable.vertexMappedTraversalDfs`/`Bfs` and the other by `DFSTraversal`/`BFSTraversal`, which had no callers at all. They now share `UnweightedTraversal`, which mirrors `WeightedTraversal` and takes the `fulfill` function that was the only difference between them; the `Traversable` methods keep their signatures and delegate. **Breaking** — see "Migrating from 1.10 to 1.11.0" below |
| 1.12.0 | **Building a graph from inconsistent triplets now fails instead of printing to stderr.** `fromTriplets` checked that the finished graph held as many adjacencies as its triplets described, wrote `WARNING: 3 != 4` to `System.err` when it did not, and built the graph anyway. The check itself was wrong: `createVerticesFromTriplet` deliberately gives a self-loop one adjacency on one vertex, while the count expected two for every two-way triplet whatever its ends, so every self-loop in an undirected graph produced a spurious warning — two of the test suite's own graphs did so on every run. The count now allows for self-loops, and a genuine mismatch is a `Failure`, framed as an internal invariant: if the graph does not hold what the triplets described, that is Gryphon's fault and a line on stderr gives a caller nothing to act on. The orientation warning beside it, which fires on no tested path, stays — but goes to an SLF4J logger rather than stderr, so an application can route or silence it. **`src/main` now writes nothing to `System.err`.** Removed: `ShortestPaths.undiscoveredEdges` and `ShortestPaths.undiscoveredVertices`, which duplicated the methods of the same names on `Graph` with the receiver moved into a parameter, and which nothing called — not the library, not the tests, not the Java façade. `Graph`'s pair survives unchanged, and its name is under review, since `filteredAdjacencies(_ => true)` filters nothing and `undiscoveredVertices` returns `Nil` on an undirected graph. The scaladoc was also swept against the signatures: five orphaned blocks (two of which had been separated from their methods, leaving `isCyclic` and `maxDegree` undocumented), twenty-four missing `@param` tags — seventeen of them the context parameters added in 1.11.0 — and several documented types that were simply wrong. Gryphon now builds against **Visitor 1.9.0**, which adds in-order traversal for binary trees, renames `Traverse` to `Visits`, splits `Behaviours.scala` into one file per type class, and eliminates the `misc` package. None of those names appears in Gryphon, so the upgrade is a version bump and nothing more here; an application that reached through Gryphon to Visitor's `Traverse` or `misc` will need Visitor's own migration note. **A triplet whose orientation disagrees with the graph is now refused.** The second half of the same defect: building a `DirectedGraph` from an undirected triplet, or the reverse, used to write a warning — to `System.err`, then to a logger — and then use the triplet anyway, so the caller received a `Success` containing a graph built partly from data the library had just called wrong, and learned of it only if somebody was reading the log. It is the same kind of thing as a parse error, so it now takes the same exit: a `Failure` naming the offending triplet and saying what to do. **`Graph.undiscoveredEdges` is renamed `adjacentEdges`, and `Graph.undiscoveredVertices` is deleted.** Neither name described its result — `undiscoveredEdges` was `filteredAdjacencies(_ => true)`, which filters nothing — and the names were left over from a design in which the caller tracked visited state, before the traversal engine took that over. `undiscoveredVertices` is deleted rather than renamed because `adjacentVertices` already does the job and does it correctly on undirected graphs, where the deleted method returned `Nil`. **The Java façade now throws a `GryphonException` it can name**, with the Scala throwable as its cause, instead of rethrowing whatever a `Try` held — so a Java caller can tell "no such resource" from "the file parsed but describes an inconsistent graph" without naming a Scala class the façade otherwise hides. **`Boruvka.mst` no longer hangs on a disconnected graph.** Its only exit was "exactly one component remains", which a disconnected graph never reaches: once each component is internally spanned there are no crossing edges, so nothing merged and the tail-recursive loop spun with identical arguments — a hang rather than a wrong answer. It now terminates when a round adds no edge, which is correct for both cases and returns the minimum spanning forest. `Kruskal.mst` was already correct, having no early exit to mislead it, and `MST.prim`'s behaviour of returning only the start vertex's component is now documented and tested rather than merely true. **`Traversable.graphNeighbours` is now `protected[core]`.** It is derived state — a type class instance built from `adjacentVertices` — and was public only because narrowing it was awkward. Note that this is a *source* break and not a binary one: Scala enforces qualified access at compile time, so the method remains public in the bytecode and MiMa is silent. A caller outside `com.phasmidsoftware.gryphon.core` that used it will no longer compile. **Breaking**: the two 1.11.0 removals, the rename and deletion above, the refusal of mismatched triplets, the façade's exception type, and the `graphNeighbours` narrowing (source only) |
| 1.13.0 | **The MST algorithms agree on a return type.** `Kruskal.mst` and `Boruvka.mst` returned a bare `Seq[Edge[V, E]]` while `MST.prim` returned a `TraversalResult`, so no caller could write one function over "an MST result". They now return the edge-keyed `TraversalResult`, which is what an edge list in order of addition actually is: positional, with no meaningful vertex key, and an order that means something — ascending weight for Kruskal, round order for Borůvka. Prim's result is a parent map and stays vertex-keyed, so the two branches of `TraversalResult` now express a real distinction instead of one being decoration; the edge-keyed branch previously had no producer outside a test. It extends `Seq`, so `map`, `exists`, `head` and `sorted` all work as before and most callers need no change at all. **Expensive graph properties are computed once.** `isConnected`, `isCyclic`, `isBipartite`, `maxDegree` and `meanDegree` become `lazy val`s, and `DirectedGraph` gains `topologicalOrder`, which `isCyclic` is derived from and which `AcyclicShortestPaths` now uses instead of sorting again — so a caller who checks `isDAG` first, as the Java façade's own scaladoc tells them to, no longer pays for two topological sorts. The façade gets this too: `JavaFacadeBridge.topologicalSort` called the algorithm directly rather than reading the memoized ordering, so the saving was Scala-only on the one API whose documentation prescribes the double sort. A `lazy val` is safe where a mutable cache would not be: a derived graph is a new object with its own uninitialised field, so there is nothing to invalidate. **`VertexMap.logger` is removed, and `slf4j-api` with it.** Nothing ever logged through it, and since 1.12.0 made the orientation warning a `Failure` there is no logging call anywhere in `src/main`. `flog` stays: it is a debugging tool, so zero call sites is its normal state and not evidence it is unused. **A graph can now be rendered, not only built.** `SerializableGraph.serialize` existed but could not be reached from a real graph, and what it emitted could not be read back: `0,1,Some(5.0)` — comma-separated where the parser wants whitespace, Scala's `Option.toString` where it wants a bare number, and no edge type at all, so directedness was lost. `EdgeGraph.unbuild` converts a graph into an `EdgeList` — one of three description shapes, which is why it is a conversion rather than `Graph` extending `SerializableGraph` — and `serialize` now writes the parser's own format. `Parseable` gains `render` as the inverse of `parse`, defaulting to `toString`, which is correct for every type here except `EdgeType`, whose `toString` is "Directed" where the parser reads ">". `EdgeList` and `VertexPairList` return to `src/main` for this, having been moved out in 1.11.0 when nothing used them. The round-trip property — parse, build, unbuild, serialize, parse — is now asserted on a real graph in both directions, which is the test whose absence let all of that sit undetected. **One of those description shapes was a duplicate.** `ProtoConnexions` and `VertexPairList` were the same type written twice — same field, same `triplets` body, differing only in that one fixed `Z` to `EdgeType` and extended `Pairs` — so the 2×2 of attributed-or-not against edge-objects-or-tuples had one cell occupied twice and another empty. `ProtoConnexions` is removed: it was the name nothing used, its sole call site being `createFromPairs` and its `parse` having none at all. `VertexPairList` keeps the name, widens to `[V, Z]` so `createFromPairs` need not narrow, and takes `parse` across, where it gains the test it never had. **Randomised iteration is documented at last.** The README said nothing about it: that adjacency iteration is deliberately shuffled, that every traversal takes a `using Random` defaulted to a fresh one, or that pinning a seed makes a run reproducible. A Scala caller who ran DFS twice, got two answers and came here to find out why found nothing — and the Java half of the same documented API behaved differently without saying so. There is now a section under Design Principles, with pointers from the first traversal example and the Java API preamble. **The Java façade stops pinning its own seeds, and takes one instead.** It pinned `Random(0)` at ten sites (`Random(42)` at one, for no recorded reason), which bought reproducibility by telling Java users something false: that `dfs` and `bfs` return a particular order. `dfs`, `bfs`, `dfsAll`, `bfsUntil`, `dijkstra`, `prim` and `kosaraju` now each have a second form taking a `java.util.Random` — the Java equivalent of `given Random`, and a generator rather than a seed so that one can span several calls. `componentIds` deliberately has no such form, because component ids are assigned by walking the vertex set and do not vary. **A generator that reached nothing is now connected.** `ConnectedComponents.components` accepted one and was annotated `@unused`: the DFS inside each component built its own, so its discovery tree varied while no seed could reach it — varying and uncontrollable at once. It now threads the caller's generator through, which is what makes that tree reproducible; the component map was never affected either way. **Breaking**: Java callers relying on the old fixed order must now pass a generator; and the two MST result types, the removal of `VertexMap.logger`, `serialize` taking a `Parseable[Z]`, `size` becoming final on the edge-keyed result (a consequence of extending `Seq`, which no caller can observe), and the removal of `ProtoConnexions` |
| 1.14.0 | **A pinned seed now reaches every algorithm that can use one.** Gryphon shuffles adjacency iteration on purpose, and 1.11.0 made that reproducible by having every path draw from the caller's `given Random` rather than an ambient generator. Four methods were missed, and all four were missed the same way: they called `adjacentVertices` or `filteredAdjacencies` without declaring a `Random` of their own, so the `= Random()` default on the method they called applied *inside* them — constructing a fresh unseeded generator per vertex and discarding it. A caller's seed stopped dead at the call site. `TopologicalSort.sort` and `traversal`, `Traversable.filteredAdjacentVertices`, and `BellmanFord.shortestPaths` (with `DirectedGraph.shortestPaths`, which delegates to it) now each take `(using Random = Random())` and thread it through explicitly — an explicit argument cannot regress to a default unnoticed, which is exactly how this arose. **Nothing they returned was ever wrong**, which is why it survived three releases: every order a topological sort produced was a valid topological order and every distance the relaxation computed was correct, so no test could fail because of it. What could not be done was reproduce a particular run — and the compiler had been saying so all along, since `-Wunused` reports `unused local definition` for a `given Random` that nothing consumes. **A rule stated from signatures rather than calls.** 1.13.0 documented, in the façade and in this README, that Kruskal, Borůvka, Bellman-Ford and acyclic shortest paths relax or sort over all edges and so could not be affected by adjacency order. True of the first two, and true of the *costs* in the other two — but it is the *predecessors* that are returned, and which of several equal-cost paths you are told about is precisely what varies. **The fourth method did not get a generator, because one would have done nothing.** `AcyclicShortestPaths.shortestPaths` and `longestPaths` look like a fifth case of the same defect and are not. All of their variation comes from `DirectedGraph.topologicalOrder`, memoized in a `lazy val` that cannot accept a generator; the only order a generator *could* reach is the order a vertex's outgoing edges are relaxed in, and that settles nothing, since each edge writes its own key in the predecessor map. Two edges can compete only as parallel edges from one vertex to one target at equal cost, which `fromTriplets` refuses to build. Measured on a diamond with both equal-cost paths present: forty seeds, one result. Adding `(using Random)` would have been a parameter that provably does nothing while reading as a guarantee of reproducibility — the same false promise as the `Random(0)` the Java façade pinned before 1.13.0 — so the signatures are unchanged and the scaladoc states plainly that the result is stable per graph instance and arbitrary across instances. The cache stays, so a caller who checks `isDAG` first still does not sort twice (#118). **The Java façade gains one more pair, not two.** `ShortestPaths.bellmanFord` takes an optional `java.util.Random`, joining the ten pairs added in 1.13.0. `ShortestPaths.acyclic` and `TopologicalSort` deliberately do not, and the façade's rule now carries a third column for them: methods that vary and cannot be pinned. Making those pinnable means a seeded route past the memoized order, which is #158. **Breaking**: four Scala methods gain a parameter, which is source-compatible but changes the erased signature, so dependent code must be recompiled rather than edited. **Also removed**: four deprecated aliases that nothing in the library used, two of them deprecated for seven releases — see "Migrating to 1.14.0" below. **Connected components joins the result hierarchy.** `ConnectedComponents.components` returned the tuple `(Connexions[V, E], Map[V, Int])`: half first-class, since `Connexions` is itself a `TraversalResult`, and half a bare `Map` — and the bare half was the one every caller used, through `val (_, componentMap) = ...`. So connected components was the one algorithm whose result could not be passed to a function written over "a vertex-keyed traversal result", alongside Prim, Dijkstra, Bellman-Ford, acyclic shortest paths and `TopologicalSort`, which is the same shape — a vertex-to-`Int` map — and has been a `TraversalResult` all along. It now returns a `ConnectedResult` case class extending `AbstractVertexTraversalResult`, carrying the discovery tree as a named field rather than an anonymous tuple half. **And it offers the partition itself**: `partition: Set[Set[V]]`, the components as sets of vertices, derived from the id map rather than stored so the two cannot drift apart. That is the view to compare between runs. The ids do not vary either, but only because they are handed out as `unvisited.head` walks a `Set` — an implementation detail, not a guarantee — whereas the partition is a property of the graph: two runs that disagreed about which id each component received would still produce the identical value. It also dissolves a trap rather than patching it, since `size` inherits as the vertex count on every `TraversalResult` and the component count is simply `partition.size`, so no member exists solely to apologise for another. **Breaking**, and source-incompatible rather than merely binary-incompatible: `val (_, m) = ...` stops compiling, and the four deprecated aliases need an edit. Migration for each is in "Migrating to 1.14.0". **And every public method now says whether its result varies.** Almost every mention of randomness used to be a `@param` tag on the generator — which describes the knob, not the consequence, and left unanswered the question a caller actually has: can the value I get back differ between two calls? Each method now carries an `@note Result:` line, in one of three categories, with a table in this README placing the whole API. The third category is new and was not expected to exist: **varies, and no seed can reach it** — `DirectedGraph.topologicalOrder` and everything reading it, because a memoized `lazy val` takes no `using` clause (#158). Two findings came out of measuring rather than reasoning. `Kruskal` and `Boruvka` are **invariant even when every edge weight is tied**, since they read the edge list rather than any adjacency iterator, while `Prim` varies — so "MST algorithm" does not predict the answer. And `Kosaraju` varies in its component *numbering* but not its *grouping*. A new `InvarianceSpec` re-runs all of these measurements, so a claim that stops holding fails the build rather than quietly becoming false documentation |
| 1.15.0 | **The DFS came-from map is now the DFS tree.** `Graph.dfs` and `dfsAll` recorded, for each vertex, the vertex it was first *seen* from. That coincides with exploration for breadth-first search, so the BFS map was always the BFS tree — and it does not for depth-first, where a vertex can be seen early from one neighbour and explored later from somewhere deeper. The difference was not a corner case: on a graph whose source is adjacent to every other vertex, every vertex is first seen from the source, so `dfs` returned a **star** where the DFS tree is a **path**. The traversal had the right answer and the journal discarded it. `dfsAll` is a depth-first *forest* again — a claim this README made, withdrew under #145 because it was not true, and can now make once more. Fixed upstream in [Visitor 1.10.0](https://github.com/rchillyard/Visitor/releases/tag/V1.10.0) (#146); BFS is unchanged. **Prim and Dijkstra are two orders of magnitude faster**, from the same upgrade. Visitor's `IndexedPrioQueue.decreaseKey` advertised O(log n) and delivered O(n log n), rebuilding the whole heap and then the whole index on every call. It had never mattered, because nothing had run this library on a large graph — until 1.14.0 added 1000-vertex fixtures and `MST.prim` took **2.3 minutes** on a graph `Kruskal` finished in 67 ms (#164). It now takes **260 ms**, and `ShortestPaths.dijkstra` on a 30,000-edge DAG drops from 3,551 ms to 147 ms. The dense Prim case is back in the scale suite, having been excluded as too slow to run. **Breaking**: no signature changes and MiMa is clean, but `dfs` and `dfsAll` return a **different map** for the same traversal of the same graph, and nothing will warn you. If you wanted the DFS tree — which is what most callers of a DFS came-from map want — you were not getting it and now are; if you depended on discovery order, say so explicitly on the Scala side with `CameFromJournal.discovery`. **And every algorithm is now reached through the problem it solves.** `Kruskal.mst` and `MST.prim` named the same problem in opposite directions, as did `BellmanFord.shortestPaths` and `ShortestPaths.dijkstra` — so a caller who found one learned nothing about the others, and the choice between algorithms, which is the real decision, was nowhere. They are gathered now: `MST.{prim, kruskal, boruvka}`, `ShortestPaths.{dijkstra, bellmanFord, acyclic, longestAcyclic}`, and a new `StronglyConnectedComponents.kosaraju`. The Java façade has had exactly this shape all along, which is the strongest argument that it is the right one — and the second time in two releases that the façade turned out to be ahead of the core it wraps. Six renames, listed in *Migrating to 1.15.0* below; the behaviour of every one is identical, and the Java API is untouched (#171). **And the two component algorithms now share a result type.** `ConnectedComponents.components` returned a `ConnectedResult` offering `partition` -- the components themselves -- while `StronglyConnectedComponents.kosaraju` returned a bare `Map[V, Int]`, so no caller could write one function over "a component decomposition". Both now extend `AbstractComponentResult`, which carries `partition` and, more to the point, carries the contract about **which view to trust**: `partition` is a property of the graph, while `map` is a labelling whose stability is an implementation detail. The asymmetry is the reason that belongs on a shared type rather than being written twice -- connected components happens not to vary its ids, strongly connected components genuinely **does**, so a caller told "the result is invariant" would be right about one and wrong about the other. `SCCResult` is now a case class rather than a type alias, so it loses the collection API: read `.map` for the labelling, `.partition` for the components (#168). **Both component algorithms get a worked example at last.** `ConnectedComponents` had none, on either side of the API — it appeared only as a row in the Algorithms table — which had become conspicuous once it gained `partition` and nothing in this README showed it. It now has a section in both the Scala and Java walkthroughs, beside strongly connected components rather than apart from it, so that the one real difference between them is visible: the undirected ids do not vary and the directed ones do (#169). The live Scala examples are also corrected to the new names, which the rename above had left behind. **And the three MST algorithms share a result type at last.** `MST.prim` returned a vertex-keyed result and `MST.kruskal`/`boruvka` a positional one, so `TraversalResult`'s key parameter was filled differently and **no function could take all three** — which surfaced immediately on trying to write one. They now return `MSTParentMap` and `MSTEdgeList`, sharing `MSTResult`, which carries `edges` and `totalWeight`. The representations are deliberately **not** normalised: Prim's parent map and Kruskal's ascending-weight order are both real information, and 1.13.0 separated the two branches for exactly that reason. What is shared is a view — the same move `AbstractComponentResult` makes for the component algorithms. This needed one addition to the hierarchy: `KeyedResult`, which carries the key as a type **member** rather than a parameter, since a type member is the thing a supertype can leave abstract and a parameter is not. Existing callers are unaffected — `MSTEdgeList` is still a `Seq` and `MSTParentMap` still has its `map` — and 794 tests needed no edit. **And the three MST algorithms are values.** They shared a result type but still had no common *function* type, because `prim` takes a start vertex and the other two do not, so a caller could not hold "an MST algorithm" and apply it. Currying puts that difference where it is: `PrimAlgorithm` is an MST algorithm **rooted at a vertex** and says so in its constructor, while the others are not rooted and no longer pretend to take something they ignore. What is left — apply me to a graph, get a spanning tree — is the one abstract method on `MSTAlgorithm`. The alternatives all lie somewhere: an `Option[V]` meaning nothing for two of three, or a start parameter two of them discard (#179). **A\* joins the shortest-path family.** `ShortestPaths.aStar(graph, start, goal, heuristic)` settles vertices in order of `g + h(v)` rather than `g`, so the frontier grows towards the goal: on a 12x12 grid with an expensive wall, **62 vertices settled with a Manhattan heuristic against 126 with none**, for the same optimal cost. The engine needed nothing new — the ordering was a literal inside `WeightedTraversal.run` and the goal was already a Visitor parameter, so both became seams. **The heuristic must be consistent, not merely admissible**: the engine never re-opens a settled vertex, so an inconsistent one returns a suboptimal path *and raises nothing*. `AStarSpec` asserts that failure deliberately, because an untested warning quietly stops being true (#162). **The acyclic shortest paths can finally be pinned — and it took two parameters, not one.** `ShortestPaths.acyclic` and `longestAcyclic` gain overloads taking the **topological order**, which is what decides their answer and which no seed could reach, being memoized in a `lazy val` (#158). They also now take a **`Random`**, which 1.14.0 argued at length they never would. That argument was wrong in its premise: it held that the only order a generator could reach was the edge order within a vertex, which could matter only for parallel edges, which `fromTriplets` supposedly refused to build. It does not refuse — #57 is about triplet *orientation*, not parallel edges — and with the topological order held fixed the recorded predecessor still varied **two ways over two hundred calls**. The old "forty seeds, one result" measurement used a diamond, which has no parallel edges and so could not have varied whatever the seed: a fixture incapable of varying proves nothing. The order-taking overloads therefore *require* the generator rather than defaulting it, since a form whose whole purpose is reproducibility should not fall back on something its caller cannot reach. The Java façade's `acyclicShortestPaths*` gain the generator pair and leave the "varies and cannot be pinned" column (#184). **Breaking**: `AcyclicShortestPaths.shortestPaths` and `longestPaths` gain a parameter — source-compatible, but the erased signature changes, so dependent code must be recompiled |
| 1.15.1 | **The library stops speaking two textbooks at once.** `docs/textbook-coverage.md` makes Sedgewick & Wayne primary and CLRS secondary, and the S&W vocabulary is observed consistently — `crossing edge`, `marked`, `edgeTo`, `digraph`, `relaxation`, fixtures cited by figure number. But CLRS terms had arrived in two places where the problem was not register but accuracy. `UndirectedGraph.isCyclic` gave the textbook rule as "a back edge to anything other than the vertex you came from", which CLRS Theorem 22.10 specifically rules out: under DFS every edge of an undirected graph is either a tree edge or a back edge, each classified at its first encounter, so the edge back to your parent is the tree edge met a second time and not a back edge the rule must then exclude. It is now stated in terms of already-visited vertices, which is also how it is implemented. And two `KosarajuSpec` tests were named "1->4 is a cross edge" and "3->6 is a cross edge" — but edge classification is a property of **one** depth-first search and not of the graph: 4 is a sink and 3 is a source, so both are routinely *tree* edges, and since adjacency iteration is shuffled neither classification was even stable between runs. The annotation did no work besides, an edge between two strong components being able to be a tree, forward or cross edge indifferently, so the names now give the one-way reachability that actually separates the components. That also removes a collision, `cross edge` (CLRS, DFS classification) having sat one letter away from `crossing edge` (S&W, the MST notion), which is correct and load-bearing in `Boruvka`. `Boruvka` in turn used the conclusion — take the cheapest crossing edge — without ever naming the **cut property** that licenses it, and now names it. `frontier` and `settled` are deliberately kept: `Frontier[F[_]]` is a Visitor type class rather than prose, and `settled` is standard shortest-path vocabulary with no S&W competitor (#189). **And #184's false premise had survived in one more place.** `isCyclic`, written for the same release, said parallel edges were handled "were `fromTriplets` ever to admit them (#57)" — the very claim #184 disproved, repeated in a method that sweep did not reach. `fromTriplets` does build them, and #57 is about triplet *orientation*; the counting rule never needed the exemption, since each parallel edge is one more than the forest bound exactly as a self-loop is. `CycleSpec` now holds the case rather than the assertion that it cannot arise. **And Borůvka is about twice as fast, for a bit-for-bit identical answer (#192).** `cheapestCrossingEdges` asked the union-find for a root once per vertex *and once per edge end*, in every round — 30,000 edge-end lookups per round on the dense scale fixture where 1,000 would do — although `wc` does not change during a scan, so every repeated call returned the same answer. Hoisting them into a map built once per round takes the sparse fixture from **17.4 ms to 10.1 ms** and the dense one from **67.3 ms to 34.7 ms**. The edge list does not change at all: the fold order, the `minBy` and the tie-break are untouched, and path compression preserves roots, so the map holds exactly what the repeated calls returned. **This came out of finally measuring #75**, which had asked since before 1.12.0 whether the per-round scan should be parallelised, and whose standing note said it would not pay for itself because a parallel version cannot use `ConnectivityOptimized`. Measured, `ConnectivityLazy` is *faster* on the sparse fixture and 4% slower on the dense one — so that note was not merely unmeasured, it was weighing the wrong thing, and the cost that mattered was the repeated lookups it never mentioned. #75 stays open for the parallel question: the scan is still 90% of a dense run even after the hoist, giving an Amdahl ceiling around 5× on eight cores, and what now decides it is the tie-break, which is observable **only because `MST.boruvka` is documented invariant**. On tied weights the MST is genuinely not unique, so that guarantee records an accident of this implementation rather than a property of the problem — no `Random` reaches Borůvka at all, so its determinism is incidental rather than pinned. A stale cross-reference goes with all this: the object-level note pointed at `minimumEdges`, and the method is `cheapestCrossingEdges`. **Deliberately not in this release:** the `.get` in the pinnable `acyclic` example. #188 proposed a throwing variant of `TopologicalSort.sort` and it was written, then held — because #193 proposes making `sort` return a `Try` instead, which would make that variant redundant, `Try.get` rethrowing with a message of its own. Adding a public method and deleting it one minor version later costs a MiMa filter and some churn for an ergonomic gain that can wait for the release that settles the question. **Breaking**: nothing. |
| 1.16.0 | **A cyclic graph now says *which* cycle.** `docs/textbook-coverage.md` had recorded the same gap twice and in the same words: `isCyclic` reports *whether*, not *which*, where S&W's `DirectedCycle` exposes the cycle — and `BellmanFord` detects a negative cycle without reporting it, which was the specific question [#72](https://github.com/rchillyard/Gryphon/issues/72) asked. `Option` is structurally incapable of closing either gap; a left-hand side is not. So `TopologicalSort.sort` and `traversal`, `DirectedGraph.topologicalOrder` and `shortestPaths`, and `ShortestPaths.bellmanFord` all return `Either[Cycle[V], …]`, where `Cycle` names the vertices and prints as `3 -> 6 -> 0 -> 3`. `TopologicalSort.findCycle` and `DirectedGraph.cycle` reach it directly, for a caller who already knows the graph is cyclic and wants to know where. **The consistency argument did not support this and is worth recording as rejected.** `Try` was proposed on the strength of `Traversable.vertexMappedTraversalBfs`, which is not a precedent: that is a blanket `Try` round a traversal, catching whatever the caller's `fulfill` throws — `Try` as exception sponge, not as "this may not exist". Every other `Try` in `src/main` is parsing or resource acquisition. `Option`, meanwhile, was used consistently for algorithmic non-existence, and a cyclic graph is **not an error**. Tidiness was therefore an argument for leaving it alone; carrying the cycle was the only thing that justified the break. **`findCycle` is a colour DFS, not an inference from the sort.** A violating edge in the order check is necessarily a back edge, so the cycle could have been recovered by searching from its head back to its tail — but then the two detectors would be one, and the cross-check in `sort` would be a restatement rather than a check. It carries its own stack rather than recursing, since the benchmark graphs run to tens of thousands of vertices, and it reads `graph.edges` rather than the shuffled adjacency iterator, so **it takes no `Random` and the cycle it reports is stable** where the order never can be. That is what lets `DirectedGraph.cycle` be a `lazy val` without acquiring the problem #131 found in `topologicalOrder`. **The negative cycle needed a different trace than the textbook one.** The usual move is to step back `V` times through the predecessor map and declare the landing point to be on the cycle. That is not safe here: `pred` is rewritten as relaxation proceeds, so the chain in hand when detection fires is not the historical walk the counting argument is about, and a fixed number of steps can land on a chain that simply ends. It follows `pred` to the first vertex met twice instead, which assumes nothing. **Java keeps its `Optional`.** Java has no `Either`, and throwing `GryphonException` with the cycle — which the façade does for other failures — would have broken every existing caller and the tests that assert `Optional.empty()`. So `TopologicalSort.sort` and the `bellmanFord` family are untouched, and `TopologicalSort.findCycle` and `ShortestPaths.findNegativeCycle` offer the detail beside them. That is a second decision rather than a consequence of the first, and it was taken the conservative way round. **One claim in #193 did not survive the decision**, and is corrected rather than quietly dropped: that issue argued the change would make [#188](https://github.com/rchillyard/Gryphon/issues/188)'s throwing variant of `sort` redundant, since `Try.get` rethrows with a message. `Either` has no `get`, so on its own this change would have left the caller who knows their graph is a DAG writing `.toOption.get` — ergonomically *worse* than the wart it replaced, and lossy besides, since `.toOption` discards the very cycle the release exists to supply. **So #188 is closed here too, by a route neither issue proposed.** `acyclic` and `longestAcyclic` gained overloads taking the sort result itself, making the call `ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag))` with nothing to unwrap. #188 had ruled out an `Option[Seq[V]]` parameter on the grounds that `None` would need a second meaning — "use the cached order" — turning a cycle into a silent fallback; that objection is sound, and it is an objection to `Option`. `Left(cycle)` cannot be read as a default, because it carries the reason. The throwing variant of `sort` is therefore not needed at all: the `.get` is gone rather than renamed, and a `Left` becomes the same `IllegalArgumentException` the two-argument form throws, with the cycle in the message. `AcyclicShortestPaths` gets the payoff in miniature: its `IllegalArgumentException` now names the cycle, where the old `getOrElse` compiled unchanged against the `Either` and would have gone on saying "graph contains a cycle" to someone who already knew. **`getConnexions` runs on the traversal engine at last — and the route was already in the codebase.** It had hand-rolled its own DFS since the beginning, because the engine could not express it: the method needs the incoming **edge**, and Visitor has no notion of an edge — `Neighbours` yields nodes. [#53](https://github.com/rchillyard/Gryphon/issues/53) offered two ways out, carrying the edge in `V` or changing Visitor's engine, and both are larger than the problem. There is a third, and `WeightedTraversal` has used it since Dijkstra and Prim were written: keep the edge bookkeeping **beside** the engine. Those two own a mutable `pred` map and expose it through `Evaluable`, and Visitor still sees only nodes. The unweighted case needs it in a simpler form, because the DFS tree parent now comes back from the engine for nothing — `CameFromJournal.exploration`, which records the last vertex to reach each one, is the DFS tree rather than the discovery star, and that is Visitor 1.10.0's fix for #146 being spent on something other than the bug that prompted it. **The parallel-edge objection is answered rather than accepted.** #53 ruled out resolving the edge from its endpoints, on the grounds that `fromTriplets` builds parallel edges — #184 established that — so "the lookup can return the wrong edge, silently". That is sound against a lookup that re-reads the graph, and the shuffle means a second read is a different list. It does not apply to one that reads *the very list the engine walked*: the adjacencies are materialised **once per vertex** and shared, the engine expands the first of a set of duplicates (`dfsTracking` pushes `childFrames ::: rest` and pops the head) and `find` returns the first match in that same list, so the two cannot disagree. Re-deriving the list per call is what would have reintroduced the ambiguity. **Measured, not assumed, and the measurement changed the release.** #53 said an engine version producing a different tree would be a silent behavioural break belonging in a minor release, and that an identical one would be patch-safe — "something to measure, not to assume". Measured against the old implementation over 200 seeds each on the undirected `dfsu` fixture, on a directed graph with parallel arcs, and on a 300-vertex, 1,800-edge graph built with replacement so that parallel edges are common rather than contrived: **600 of 600 seeds agree, edge for edge**. So this is not breaking, and `ConnectedComponents` — its only caller — returns exactly the trees it did before. **And `Connexions` stays a parent map.** [#76](https://github.com/rchillyard/Gryphon/issues/76) asked whether it should become a rooted tree instead, since the map permits shapes the algorithm never produces. It should not, and the reason is complexity rather than taste: the two things callers do with it are "how did I reach `v`", which is O(1) on a parent map, and "the path from `v` back to the root", which is O(depth), and both are worse through a downward structure. There is nothing to buy them back with, a traversal being Ω(n log n) already. What the issue identified correctly is that walking **down** meant inverting the map by hand, and that is now `RootedForest` — derived rather than stored, the same move `AbstractComponentResult.partition` makes and for the same reason: two representations kept side by side can drift apart and a derived one cannot. **It is a forest, and finding that out is what killed the tree design.** `getConnexions` returns one tree, but `ConnectedComponents` unions one such map per component into a single `Connexions`, so `ConnectedResult.connexions` carries one root per component. A `root: V` field would have been wrong for it, and an `Option[V]` would have answered `None` for the one value a caller most wants to walk downward — a silent empty where the honest answer names three. So the roots are a `Set`, a tree is the one-root case, `isTree` is how you ask, and an empty forest is deliberately not a tree. That also agrees with `dfsAll`, a depth-first *forest* since 1.15.0. **The vocabulary is shared rather than bolted onto one type.** `Connexions` is one of **four** parent maps here — the others come from `dijkstra` and `aStar`, from `acyclic` and `longestAcyclic`, and from `MST.prim` — and all four have the invariants #76 lists. Giving the downward view to one of them would have created an asymmetry rather than removed one, so `forest`, `parentOf` and `pathTo` are extensions on `AbstractVertexTraversalResult` bounded by `T <: Edge[V, E]`, which is what selects the parent maps from results like `VertexTraversalResult[V, Int]` that have no parent to speak of. `Connexions` declares `forest` as a `lazy val`, which takes precedence, because `ConnectedResult` holds one for a whole graph and re-deriving it in a loop would be O(n²). Making the invariants *structural* is still not done, and is deliberately left to the graph type hierarchy ([#86](https://github.com/rchillyard/Gryphon/issues/86), for 2.0.0) rather than settled one type at a time. **A Bench configuration, and a random-graph generator** ([#194](https://github.com/rchillyard/Gryphon/issues/194)). `sbt Bench/test` runs measurements: compiled in CI and never run there, because a timing taken in a shared container measures the container, and code behind `-Werror` that nothing compiles rots. It exists because #192's hoist and the #75 baseline were both justified by numbers written in throwaway clones and deleted afterwards — the release notes record the conclusions and nothing records the experiments, so they could not be reproduced from this repository. `RandomGraph` is an Erdős–Rényi generator parameterised by `Probability` or `MeanDegree`, using Batagelj–Brandes edge selection so it costs O(n + m) rather than testing all O(n²) pairs. It is **not** the generator behind the `Scale` fixtures, which builds a spanning tree first so that connectivity holds by construction; this one does not guarantee a connected graph, and drops isolated vertices, so `order` can be less than `n`. Both should stay — they answer different questions. See `src/bench/README.md`. **The result types move to `core`, and the module says what it is for at last** ([#190](https://github.com/rchillyard/Gryphon/issues/190)). `traverse` held both the algorithms and the shapes their answers come back in, so `TraversalResult` — which every algorithm returns and none of them is — sat among them. It is now in `core` with `Connexions`, `VertexTraversalResult`, the `MST` result types and `RootedForest`: thirteen types, one package line, no change to any member. `GraphTraversal.scala` deliberately **stayed**, and the reason is the other half of the issue. The package looked unbalanced — `ShortestPaths.scala` has `AcyclicShortestPaths.scala` and `BellmanFord.scala` beside it, `MST.scala` has `Kruskal.scala` and `Boruvka.scala`, while `ConnectedComponents` and `TopologicalSort` have no second file at all — and that was read as surplus files. It is not. **The split is exactly the line between the algorithms the traversal engine can express and the ones it cannot**: a frontier, a neighbour rule and a cost rule give you Dijkstra, A\* and Prim, which fall out of `Traversal` and need no file; sorting edges then union-finding (Kruskal), rounds over components (Borůvka), V−1 sweeps over the edge set (Bellman–Ford), relaxation in topological order, and two depth-first passes with bookkeeping between them (Kosaraju) do not. That is the most informative thing in the module and nothing said it aloud, so `GraphTraversal.scala` now does. All five of those objects have been `private[traverse]` since 1.15.0 (#171), so keeping them in their own files costs a caller nothing — they are reached as `MST.kruskal`, never `Kruskal.mst`. **Fifty MiMa filters for one change, and that is the honest count.** A package move of public types is a source break first: every import naming one has to be edited, and the compiler says so at the import line. The binary report then lists it three ways — the moved classes under their old names, every signature that mentioned one, and every hierarchy that extended one — so `ConnectedResult`, `SCCResult`, `TopologicalSort` and the MST algorithm classes all appear although none of them moved. There is deliberately no deprecated alias, because a type alias cannot bridge a package move for the JVM: the class file is at the new name and nothing can be at both. **And the edge hierarchy stops straddling the boundary** ([#200](https://github.com/rchillyard/Gryphon/issues/200)). Moving the result types exposed something: `core` suddenly depended on `adjunct`, which it never had before, because `Edge` and `Connexion` are in `core` while every concrete subtype — `DirectedEdge`, `AttributedDirectedEdge`, `OrderedEdge`, `UndirectedEdge` — was in `adjunct`. So `Connexions`, which normalises to `DirectedEdge` so that `white` is reliably the parent, and `RootedForest`, which matches `UndirectedEdge` to find the parent on the far side, both had to reach up. An abstraction in one package with all four of its implementations in another is not a layering, it is a split. `DirectedEdge.scala` and `UndirectedEdge.scala` import from `core` and nothing else, so both move into it, and `core -> adjunct` goes away entirely — those two files were the only reason it existed. `adjunct` keeps what its name suggests: `DirectedGraph`, `UndirectedGraph` and `AbstractAdjunctGraph`. **Seven more MiMa filters, not forty.** The estimate before doing it was thirty to forty, on the grounds that `AttributedDirectedEdge` appears throughout the API. It is seven, because the fifty filters from #190 exclude by *symbol name with no signature*, and a filter written that way covers every overload and every signature mentioning that symbol — so the methods taking or returning an edge were already covered, and what remained was the four classes and their three companions. **Still not fixed, and deliberately**: `adjunct` also holds `Connectivity`, `DisjointSet`, `ParentSize` and `WeightedUnion`, which are union-find and not graph adjuncts by any reading. That is a fair question about what `adjunct` is for, and it deserves to be asked on its own rather than smuggled in behind a two-file move. **Breaking**: five result types change from `Option` to `Either`, and seventeen types change package. Both are listed in *Migrating to 1.16.0* below; the Java API is unchanged by either. Neither #53 nor #76 is breaking: both are additive, MiMa is clean for both, and #53 is bit-identical to what it replaces. |
| 1.17.0 | **Dijkstra is five times faster on a large graph, because the frontier now holds one entry per vertex rather than one per edge**, and Prim and A\* share that frontier ([#216](https://github.com/rchillyard/Gryphon/issues/216), via [Visitor 1.11.0](https://github.com/rchillyard/Visitor/releases/tag/V1.11.0)). A new benchmark, `DijkstraBench` ([#208](https://github.com/rchillyard/Gryphon/issues/208)), compared Gryphon with an array-based Dijkstra written the way a competent Java student would write it, on the same random graphs. Gryphon was 24–103× slower at mean out-degree 4 and 226–379× slower at 16, far more than the 10× a student's own Java code had suggested. Profiling at 64,000 vertices and out-degree 16 found about three quarters of the time in Visitor's `IndexedPrioQueue.take`, and the reason was not the immutable heap as such. Visitor's queue indexed whole `(cost, vertex)` elements while its visited set keyed them on the vertex, so every relaxation added an entry, and most of the run was spent taking entries the visited set then threw away. Gryphon made it worse: `WeightedTraversal`'s `CostUpdate` called `decreaseKey` onto an element the engine had already offered, which left two identical entries. Visitor 1.11.0 keys both sides by one `NodeIdentity`; Gryphon declares `NodeIdentity.bySecond` and its `CostUpdate` goes back to bookkeeping only. The 64k/16 median drops from about 7.0 s to 1.27 s, and the gap to the array baseline to 49–78× at degree 16 and 16–52× at degree 4. What remains is the immutable heap and index themselves. **Two smaller costs found by the same profile.** `RandomIterator` removed each element from a `ListBuffer`, so drawing all of a vertex's adjacencies was quadratic in its degree; it now shuffles with an incremental Fisher–Yates over an array, kept in its own private `RandomArrayIterator` ([#210](https://github.com/rchillyard/Gryphon/issues/210), [#212](https://github.com/rchillyard/Gryphon/issues/212)). The randomness is unchanged in kind, but a given seed now yields a different order. `filteredAdjacencies` rebuilt the adjacency set on every call although every caller accepts every adjacency; it now filters lazily after shuffling ([#214](https://github.com/rchillyard/Gryphon/issues/214)), and for a predicate that accepts everything the order is identical, element for element. **Longest paths reach Java properly** ([#204](https://github.com/rchillyard/Gryphon/issues/204)). Reversing the comparator on the custom `acyclic` overload always computed longest paths, but nothing said so, so it was an implementation detail that happened to be load-bearing. It is now documented as the contract, and a test holds it to `longestAcyclic`. `Double` callers get `ShortestPaths.longestAcyclic(g, start)` and its order-taking form, rather than restating addition and zero. **An abandoned sketch is deleted** ([#205](https://github.com/rchillyard/Gryphon/issues/205)): the 2023 games framework (`games.Game`, `Move`, `Positions`, and `applications.game`'s `Sudoku` and `TicTacToe` with their square and player classes) and an empty `applications.dp.Knapsack`. Never implemented (neither game could end, `isComplete` being the literal `false`), never referenced, never tested, and not reachable from Java. Also: a Java test for `ShortestPaths.aStar`, which had none ([#206](https://github.com/rchillyard/Gryphon/issues/206)). **Breaking**: the nine deleted classes (seventeen MiMa filters, counting companions), and Visitor 1.11.0, which is itself a breaking release, for anyone using Visitor's `IndexedPrioQueue` or `bestFirstWeighted` directly. Gryphon's own API is otherwise unchanged. See *Migrating to 1.17.0* below |
| 1.17.1 | **The Java façade is 2–7× faster per call, and Dijkstra's queue no longer copies itself** ([#227](https://github.com/rchillyard/Gryphon/issues/227)). A Java user's own benchmark (a hand-written heap Dijkstra against `ShortestPaths.dijkstra`, both through Java) put Gryphon 11–134× behind after 1.17.0, and a profile showed most of that was not Dijkstra at all. **The façade rebuilt the graph on every call** ([#223](https://github.com/rchillyard/Gryphon/issues/223)). The Scala graph cached by the Java `Graph` carries no weights, so every weighted algorithm rebuilt a weighted one from the edge list, used it once and threw it away: 81% of a call at 1,000 vertices and degree 30. A `WeightedGraph` now hands the algorithms a snapshot of its edges which builds each Scala graph once and keeps it until the graph is next mutated. Weighted graphs also keep isolated vertices on the way to Scala, as unweighted ones already did. `weightedEdges()` is unchanged. **And that rebuild was quadratic in vertex degree** ([#224](https://github.com/rchillyard/Gryphon/issues/224)). `Unordered.+` copied the whole collection to add one element, and every edge added to any graph goes through it, so a vertex of degree d cost O(d²) to build. It now adds one element, and a `Bag` holds a `Vector`, which keeps insertion order. Together, a façade Dijkstra call on 1,000 vertices at degree 30 goes from 110 ms to 16 ms, and on 5,000 at degree 30 from 714 ms to 92 ms; against that user's code the gap is now 14–23× (43× at 5,000/30), which is Dijkstra itself. **Visitor moves to 1.12.0** ([#221](https://github.com/rchillyard/Gryphon/issues/221), [release](https://github.com/rchillyard/Visitor/releases/tag/V1.12.0)), whose `IndexedPrioQueue` keeps one mutable heap behind its immutable API, made persistent by rerooting. `DijkstraBench` at 64,000 vertices goes from 1,538 ms to about 1,230 ms at degree 16 and from 619 ms to 392 ms at degree 4. Gryphon's own API is unchanged and binary-compatible with 1.17.0. Visitor 1.12.0 is a binary break only for code using Visitor's `IndexedPrioQueue` directly; see *Migrating to 1.17.1* below |
| 1.17.2 | **Dijkstra, A\* and Prim walk each settled vertex's adjacencies once, not twice** ([#236](https://github.com/rchillyard/Gryphon/issues/236)). After 1.17.1 a profile of `DijkstraBench` at 64,000 vertices and degree 16 put a quarter of the time in `WeightedTraversal`'s `CostUpdate`, and half of that was work already done: Visitor's engine asks its `Neighbours` what to offer the frontier and then its `CostUpdate` what bookkeeping to do about the same neighbours, and each of them filtered and costed the vertex's edges for itself, shuffling a second `RandomIterator` for an order nobody needed ([#231](https://github.com/rchillyard/Gryphon/issues/231)). A small `SettledExpansion` now makes the walk once and hands it to both, recognising the node by reference and expanding afresh for any other, so a different call sequence would cost time and never correctness. `CostUpdate` falls from 22.6% to 12.8% of the profile and the median from about 900 ms to about 710 ms; through the Java façade, on a Java user's benchmark at 5,000 vertices and degree 30, its share falls from 31% to 17%. Doing this in Visitor instead was considered and declined: the engine could hand `CostUpdate` the neighbours it offered, but those are `(cost, vertex)` pairs, and `CostUpdate` also needs the edge each came by. **The bookkeeping is one tested class** ([#233](https://github.com/rchillyard/Gryphon/issues/233)). The parallel `bestCost` and `pred` maps, which always changed together, are one `CheapestEdges` table, and the decision about each neighbour (record a first discovery; on a strict improvement, update only if the frontier still holds the vertex, as Prim requires) is its `relax`, with tests of its own. This is for clarity, not speed: it was expected to save hashing and measurably does not, because the remaining cost of a lookup is memory traffic on boxed vertex keys rather than the number of hash calls. Removing that means numbering the vertices ([#235](https://github.com/rchillyard/Gryphon/issues/235)). Binary-compatible with 1.17.1; see *Migrating to 1.17.2* below for the one observable change |
| 1.17.3 | **The same code as 1.17.2, published by mistake** ([#240](https://github.com/rchillyard/Gryphon/issues/240)). The release steps meant for Visitor 1.12.1 ran in this repository instead. Every class and TASTy file is identical to 1.17.2's, and so is the Visitor dependency (1.12.0); only the version in the manifest differs. Use either |
| 1.17.4 | **Dijkstra, A\* and Prim stop hashing vertices when the vertices are numbered** ([#242](https://github.com/rchillyard/Gryphon/issues/242)). Gryphon now uses Visitor 1.12.1. Its visited set is a set of generation stamps shared between versions ([Visitor#71](https://github.com/rchillyard/Visitor/issues/71)), which halves the visited set's share of a Dijkstra profile on every graph. And for a graph whose vertices are non-negative `Int`s, with the largest under about twice the vertex count, a weighted traversal now declares Visitor's dense node identity ([Visitor#72](https://github.com/rchillyard/Visitor/issues/72)), so its priority queue's index and its visited set are arrays and neither hashes. The graph checks this once, lazily. Any other graph, including one with sparse `Int` ids, keeps hashing, so the arrays never grow beyond about twice the vertex count. In `DijkstraBench` at 64,000 vertices and degree 16, samples ending in hash lookups fall from 35% to 7%; what remains is the traversal's own cheapest-edge map (#235). Results are unchanged, and there is nothing to migrate |
| 1.17.5 | **Dijkstra, A\* and Prim number the vertices of any graph, so they stop hashing whatever the vertex type** ([#235](https://github.com/rchillyard/Gryphon/issues/235)). A graph numbers its vertices once, lazily, and a weighted traversal runs on those numbers, so its frontier, visited set and cheapest-edge table are arrays. 1.17.4 did this only for densely numbered `Int` vertices (#242). In `DijkstraBench` the numbered traversal is 1.2–1.8 times faster than the vertex-keyed one, for `Int` and `String` vertices alike; what remains is allocation, boxing and building the result. The vertex-keyed traversal is still available as `runDirect`. For a fixed seed, ties may be broken differently, so a traversal may return a different valid result. `WeightedTraversal.frontierOrdering` and `destination` are deprecated and no longer used; override `priority` instead of `frontierOrdering`. Also new: `ShortestPaths.dijkstraUntil`, which stops at a goal ([#249](https://github.com/rchillyard/Gryphon/issues/249)). Binary-compatible |

### Migrating to 1.17.2

**Nothing to change.** The API is as it was, and binary-compatible.

**For a fixed seed, ties may break differently.** Each settled vertex now draws its neighbour
order from the `Random` once rather than twice, so a given seed produces a different sequence of
draws from 1.17.1. Where several edges reach a vertex at the same cost, the one recorded as its
predecessor can differ. Costs and path lengths are unchanged.

### Migrating to 1.17.1

**Nothing to change if you use Gryphon alone.** Its API is as it was, and binary-compatible.

**Visitor moves to 1.12.0.** It matters only if your own code uses Visitor's `IndexedPrioQueue`
directly: it is no longer a case class, so code compiled against Visitor 1.11.0 that called its
`copy`, `unapply` or `Product` methods needs recompiling, and equality between queues is now by
reference. See Visitor's *Migrating to 1.12.0*.

### Migrating to 1.17.0

**Most code needs no change.** Gryphon's own signatures are as they were. Two things can affect you:

**The 2023 games sketch is gone** (#205). If you imported anything from
`com.phasmidsoftware.gryphon.games`, `com.phasmidsoftware.gryphon.applications.game` or
`com.phasmidsoftware.gryphon.applications.dp`, it was a stub that did nothing (neither game could
end), so delete the import and whatever used it.

**Visitor moves to 1.11.0**, a breaking release. It matters only if your own code uses Visitor's
weighted machinery directly rather than through Gryphon. An `IndexedPrioQueue` now needs a
`NodeIdentity` in scope (`NodeIdentity.bySecond` for `(cost, vertex)` elements), and
`bestFirstWeighted` no longer takes a `VisitedSet`. See Visitor's *Migrating to 1.11.0*.

**A seed gives a different order than before** (#210). The shuffle is now Fisher–Yates, so a
`Random` with the same seed draws a different, equally random, adjacency order. A test that pinned
a particular traversal order for a particular seed needs its expected value updated; a test that
asserts on what does not vary (costs, reachability, component membership) does not.

### Migrating to 1.16.0

**One import moves.** The result types left `com.phasmidsoftware.gryphon.traverse` for
`com.phasmidsoftware.gryphon.core` (#190):

```scala
import com.phasmidsoftware.gryphon.traverse.{Connexions, TraversalResult, VertexTraversalResult}  // 1.15.x
import com.phasmidsoftware.gryphon.core.{Connexions, TraversalResult, VertexTraversalResult}      // 1.16.0
```

The four concrete edge types move the same way, out of `adjunct` (#200):

```scala
import com.phasmidsoftware.gryphon.adjunct.{AttributedDirectedEdge, DirectedEdge, UndirectedEdge}  // 1.15.x
import com.phasmidsoftware.gryphon.core.{AttributedDirectedEdge, DirectedEdge, UndirectedEdge}     // 1.16.0
```

`OrderedEdge` goes with them. `adjunct` keeps the graph implementations — `DirectedGraph`,
`UndirectedGraph`, `AbstractAdjunctGraph` — and the union-find types, so an import of
`DirectedGraph` or `UndirectedGraph` is unaffected.

That is the whole edit — no type, member or behaviour changed with any of it. The full list of
moved result types is
`KeyedResult`, `TraversalResult`, `AbstractEdgeTraversalResult`, `AbstractVertexTraversalResult`,
`AbstractComponentResult`, `EdgeTraversalResult`, `VertexTraversalResult`, `Connexions`,
`MSTResult`, `MSTParentMap`, `MSTEdgeList`, and the new `RootedForest` and `Branch`. The
algorithms did **not** move: `ShortestPaths`, `MST`, `TopologicalSort`, `ConnectedComponents`,
`StronglyConnectedComponents` and the `Traversal` classes are all still in `traverse`, as are
`ConnectedResult` and `SCCResult`, which are results of particular algorithms rather than the
shared vocabulary.

There is no deprecated alias for the old names, because a type alias cannot bridge a package move
for the JVM — the class file is at the new name and nothing can be at both. So this is a source
break the compiler reports at the import line, which is the cheapest kind to fix.

**Five methods also changed their result type.** The compiler finds every one of them, and `Either` is
right-biased, so `map`, `flatMap`, `foreach`, `getOrElse` and `toOption` behave as they did on
`Option`:

| was | now | the usual edit |
|---|---|---|
| `TopologicalSort.sort(g): Option[Seq[V]]` | `Either[Cycle[V], Seq[V]]` | `case Some(o)` → `case Right(o)`; `case None` → `case Left(cycle)` |
| `TopologicalSort.traversal(g): Option[TopologicalSort[V]]` | `Either[Cycle[V], TopologicalSort[V]]` | as above |
| `DirectedGraph.topologicalOrder: Option[Seq[V]]` | `Either[Cycle[V], Seq[V]]` | `.isEmpty` → `.isLeft`, `shouldBe None` → `.isLeft shouldBe true` |
| `DirectedGraph.shortestPaths(start): Option[…]` | `Either[Cycle[V], …]` | `.get` → `.getOrElse(…)` or a match |
| `ShortestPaths.bellmanFord(g, start): Option[…]` | `Either[Cycle[V], …]` | as above |

The one trap is `.get`, which `Option` has and `Either` does not — so it will not compile rather
than misbehave. `.toOption.get` keeps the old behaviour exactly, but it discards the `Cycle`
before throwing an empty `NoSuchElementException`, which is the information this release exists
to supply. Prefer `getOrElse` with a message, or a match.

The commonest `.get` of all had its own issue, #188:

```scala
ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag).get)   // 1.15.x
ShortestPaths.acyclic(dag, 0, TopologicalSort.sort(dag))       // 1.16.0
```

`acyclic` and `longestAcyclic` gained an overload taking the sort result itself, so there is
nothing to unwrap. A `Left` becomes the same `IllegalArgumentException` the two-argument form
throws on a cyclic graph, with the cycle named in the message. The `Seq[V]` overloads remain,
for callers holding an order from somewhere else. Both additions are source- and
binary-compatible.

`isCyclic` is unchanged in both meaning and signature. The Java API is unchanged.

### Migrating to 1.15.0

**Six entry points are renamed.** Every algorithm is now reached through an object named for the
*problem*, with a method named for the *algorithm*:

| was | now |
|---|---|
| `Kruskal.mst(g)` | `MST.kruskal(g)` |
| `Boruvka.mst(g)` | `MST.boruvka(g)` |
| `BellmanFord.shortestPaths(g, s)` | `ShortestPaths.bellmanFord(g, s)` |
| `AcyclicShortestPaths.shortestPaths(g, s)` | `ShortestPaths.acyclic(g, s)` |
| `AcyclicShortestPaths.longestPaths(g, s)` | `ShortestPaths.longestAcyclic(g, s)` |
| `Kosaraju.stronglyConnectedComponents(g)` | `StronglyConnectedComponents.kosaraju(g)` |

`MST.prim`, `ShortestPaths.dijkstra`, `ConnectedComponents.components` and `TopologicalSort.sort`
are unchanged — they already had this shape, which is half of why the inconsistency was worth
fixing: `MST.prim` and `Kruskal.mst` named the same problem in opposite directions.

The five algorithm objects are now `private[traverse]` implementation homes. The **Java façade is
entirely unaffected** — `MinimumSpanningTree.{prim, kruskal, boruvka}`,
`ShortestPaths.{dijkstra, bellmanFord, acyclic}` and `StronglyConnectedComponents.kosaraju` have
had exactly this shape all along, which is the strongest evidence that the shape is right.

`SCCResult` moves from `Kosaraju.scala` to `StronglyConnectedComponents.scala`. The name and the
type are unchanged, so no import needs editing unless you imported it by file.

**The behaviour of every one of these is identical.** This is a rename, not a reimplementation.

**`SCCResult` stops being a `Map`.** It was `type SCCResult[V] = Map[V, Int]` and is now a case
class, so the collection API is no longer available on it directly:

| was | now |
|---|---|
| `result(v)` | `result.map(v)` |
| `result.values`, `.keySet`, `.size` | `result.map.values`, `.map.keySet`, `.map.size` — or `result.keySet` and `result.size` from the trait |
| `result.groupBy(_._2)...` to get the components | **`result.partition`** |

That last row is the point of the change. The ids Kosaraju assigns genuinely vary between runs —
they come from traversal order, which is shuffled — so deriving the grouping by hand was
something every caller had to do and could get wrong. `ConnectedComponents` has offered
`partition` since 1.14.0; this gives the other component algorithm the same, through a shared
`AbstractComponentResult`.

`ConnectedResult` is unaffected at the call site: `partition` simply moved up to the supertype.

**Two signatures changed shape**, both source-compatible but not binary-compatible, so
dependent code must be recompiled rather than edited:

- `MST.prim` now returns `MSTParentMap` and `MST.kruskal`/`boruvka` return `MSTEdgeList`,
  all three sharing `MSTResult` (#177). `MSTEdgeList` is still a `Seq` and `MSTParentMap`
  still has its `map`, so call sites are unaffected — 794 tests needed no edit.
- `AcyclicShortestPaths.shortestPaths` and `longestPaths` gain a `(using Random)` (#184).
  The parameter has a default, so existing calls still compile.

Both are covered by filters in `src/main/mima-filters/1.14.0.backwards.excludes`.

**The order-taking overloads require a generator.** `ShortestPaths.acyclic(g, s, order)` and
`longestAcyclic(g, s, order)` take a `Random` with **no** default — Scala forbids defaults on
two overloads of one name, and the forced choice is the right one here. If you call them, put
a `given Random` in scope.

**One behaviour changed, and it is silent.** `Graph.dfs` and `Graph.dfsAll` return a different
map than they did in 1.14.x — the DFS tree rather than a discovery map. Nothing in the type
system or the compiler will tell you.

- If you used it as the DFS tree, you were getting something else and now get what you wanted.
- If you walked it back for *a* path to the source, both old and new answers do that correctly.
- If you specifically wanted discovery order, build the visitor with
  `CameFromJournal.discovery` on the Scala side; the Java façade offers only the tree.

`bfs` is unchanged, since discovery and exploration coincide for breadth-first search.

**A DFS tree is not generally a path**, and no test should assume it is. Which tree you get
depends on adjacency order, and that is shuffled — so the search may descend, backtrack, and
leave one vertex with several children. A test that pins a particular tree needs to pin the seed.

### Migrating to 1.14.0

Most code needs no change beyond recompiling. The generator parameters added in this release
carry defaults, so existing call sites still compile; they changed the erased signature rather
than the source one.

Four deprecated aliases are removed, and these do need an edit. Each had been deprecated for
several releases, and none of them had a call site left anywhere in the library:

| removed | use instead | deprecated since |
|---|---|---|
| `com.phasmidsoftware.gryphon.util.GraphException` | `com.phasmidsoftware.gryphon.core.GraphException` | 1.7.0 |
| `Traversable.N` | `Traversable.order` | 1.9.0 |
| `Traversable.M` | `Traversable.size` | 1.9.0 |
| `DiscoverableVertex[V]` | `SimpleVertex[V]` | — |

`ConnectedComponents.components` also changes shape, and this one is a source change rather than
a rename. It returned the tuple `(Connexions[V, E], Map[V, Int])` and now returns a
`ConnectedResult[V, E]`:

| was | now |
|---|---|
| `val (_, componentMap) = ConnectedComponents.components(g)` | `val componentMap = ConnectedComponents.components(g).map` |
| `val (connexions, _) = ConnectedComponents.components(g)` | `val connexions = ConnectedComponents.components(g).connexions` |
| grouping the id map by hand | `ConnectedComponents.components(g).partition` |

The Java façade is unaffected: `ConnectedComponents.componentIds` and `.components` keep their
signatures.

`order` and `size` are the standard graph-theory terms for the vertex and edge counts, and are
what the Java façade has always called them; a single capital letter also reads as a type
parameter in Scala, which neither of these was. The two `GraphException`s were once distinct,
unrelated classes, so catching one did not catch the other — `core` has been the only one since
1.7.0. `DiscoverableVertex` became an alias for `SimpleVertex` when the `discovered` flag was
removed; it is the one with no `since` version, and so the one most likely to surprise.

### Migrating from 1.10 to 1.11.0

Most code needs no change beyond recompiling. The generator parameters added in this release all
carry defaults, so existing call sites still compile.

These cases do need attention:

- **If you called `bag.iterator` expecting a shuffled order**, you now get insertion order. Use
  `bag.randomIterator`, with a `given Random` in scope, to get the old behaviour — this time
  reproducibly.
- **If you implemented `Bag` or `Unordered` yourself**, you must now also implement
  `randomIterator(using Random)`.
- **If you called `VertexMap.addEdges(edgeList)`**, pass the sequence instead:
  `addEdges(edgeList.edges)`, or simply hold a `Seq[Edge[V, E]]` in the first place. `EdgeList`
  itself has moved to the test tree, along with `VertexPairList`.
- **If you called `VertexMap.createFromVertexPairList(vpl)`**, it is now
  `VertexMap[V].addVertexPairs(vpl.pairs)`, which is what that method did.
- **If you loaded a `.graph` file with no attribute column**, such as `dag.graph` or
  `dfsu.graph`, build it as `[V, Unit]` rather than `[V, Double]`. The latter used to appear to
  work and produced edges whose `attribute` threw when read. A file that mixes weighted and
  unweighted lines no longer loads at all, into any graph.
- **If you implemented your own edge-attribute type that should accept absent attributes**,
  give it a `given AbsentAttribute[YourType]` whose `maybeValue` is the value standing for
  absence. Without one, attributeless triplets are refused, which is the right default.
- **If you constructed `DFSTraversal[V]()` or `BFSTraversal[V]()`**, those still work and still
  mean the identity traversal. What changed is that both now carry a `fulfill` function, so
  `DFSTraversal(f)` maps each visited vertex through `f` — which is what
  `vertexMappedTraversalDfs(f)` does, and that method now delegates here. Pattern matches on
  these case classes, and uses of `copy()`, need updating.
- **If you called `edgeTraverse` on a `TraversalResult`**, the method now exists only on the
  edge-keyed branch, which is the only place it ever worked — on a vertex-keyed result it
  threw. `TraversalResult.edgeTraversal` returns `AbstractEdgeTraversalResult`, so code that
  takes its result and calls `edgeTraverse` needs no change.

If you want reproducible traversals, put a seeded generator in scope:

```scala
given Random = Random(42)
```

Every randomised path now consults it, which was the point: before this release, that `given`
reached the `randomAdjacencies` path and not the bag path, and the compiler reported it as an
unused definition — which, under `-Werror`, made correct-looking code fail to build.

This matters most for results that depend on adjacency order. Which predecessor
`getConnexions` records for a vertex, and so what `Connexions.create` returns, is one such:
on an undirected graph a vertex has several possible predecessors and the traversal records
whichever it reached first. Pin a seed if you need that to be repeatable.

### Migrating from 1.8 to 1.9.0

Most code needs no change at all, and the rest the compiler will find for you. Unusually for a
breaking release, the two most visible changes are *deprecations* rather than removals: `N` and `M`
still compile.

| 1.8 | 1.9.0 | Why |
|---|---|---|
| `graph.N` | `graph.order` | *Order* is the standard graph-theory term for the number of vertices, and is what the Java façade has always called it. `N` remained as a deprecated alias until 1.14.0, which removed it. |
| `graph.M` | `graph.size` | Likewise *size* for the number of edges. `M` remained as a deprecated alias until 1.14.0, which removed it. A single capital letter also reads as a type parameter in Scala, which these are not. |
| `RelaxableVertex`, `Vertex.createRelaxableWithSet`, `DiscoverableRelaxableVertex` | the traversal API — `ShortestPaths.dijkstra` and friends | Relaxation moved into the traversal in 0.2.5, when the frontier became `(cost, vertex)` tuples. Nothing in the library had used these since. |
| `Traversable.bfse` | — | It was a stub that returned its own argument, so it reported every graph as having no edges. Nothing called it. |
| `VertexMap.M` | `graph.size` | It read a mutable counter that `+` incremented on the *receiver* while returning a map whose own count was always 0. Counting edges belongs to the graph. |
| implementing `Traversable` or `Graph` yourself | implement `order`; implement `size` on `EdgeTraversable` | `size` moved down to `EdgeTraversable`, because counting edges needs to know what an edge is — a `VertexMap` is a `Traversable` and cannot tell half an undirected edge from a whole directed one. |
| subclassing `AbstractVertexTraversalResult` | `unit` returns your concrete type | So that `+` need not cast its own result back down. |
| `EdgeList[V, E, Z]` with an unrelated `Z` | `Z >: EdgeType` | `Z` was unbounded, which made a cast inside `triplets` sound only for `Z = EdgeType` — the one instantiation anyone uses. |

Unchanged, in case you expect otherwise: `directedGraph.addEdge(e)` still takes a `DirectedEdge`
and still returns a `DirectedGraph`, though its erased signature moved to the new
`AbstractAdjunctGraph` base; and every algorithm gives the same answers as in 1.8.1.

### Note on 1.9.0: the traversals are now pure

`isCyclic`, `isBipartite`, `BellmanFord`, `AcyclicShortestPaths` and `getConnexions` carried their
working state in mutable collections. They now thread it immutably. Results are identical — this is
an internal change, and each of those methods was already referentially transparent.

It is not free, and the cost was measured rather than assumed, on a 1491-vertex, 6000-edge graph:

| | 1.8.1 | 1.9.0 |
|---|---|---|
| `isCyclic` | 0.023 ms | 0.061 ms |
| `isBipartite` | 0.031 ms | 0.081 ms |
| `BellmanFord.shortestPaths` | 0.800 ms | 1.125 ms |
| `getConnexions` | 3.155 ms | 3.851 ms |

Two algorithms that did not change — `TopologicalSort` and `filteredAdjacencies` — were measured
alongside as controls and came out at 1.00–1.03×, which is what makes the rest readable as signal.

With these, and with `VertexMap`'s `edgeCount`, no mutable state remains in the permanent structure
of a graph. The one exception left in the library is `GraphTraversal`'s decrease-key bookkeeping for
Dijkstra and Prim, which is an algorithmic question rather than a refactor.

### Migrating from 1.x to 1.8.0

Most code needs no change. Everything below is a compile error rather than a silent change of
behaviour, so the compiler will find each site for you.

| 1.x | 1.8.0 | Why |
|---|---|---|
| `com.phasmidsoftware.gryphon.util.GraphException` | `...core.GraphException` | The two identical classes are now one. The old name was a deprecated alias until 1.14.0, which removed it; the class is gone from the jar, so recompile. |
| `GraphException` caught as a checked exception in Java | unchecked | It extends `RuntimeException`, so a Java caller can finally write `catch (GraphException e)` — previously javac refused. |
| `trait DAG[V, E]` | `ShortestPaths.acyclic` (named `AcyclicShortestPaths.shortestPaths` until 1.15.0) | `DAG` extended the `DirectedGraph` case class, so nothing could implement it. Nothing did. |
| `trait HasZero[T]` | `cats.kernel.Monoid[T]` | Unused dead code; Cats is the answer its own comment pointed at. |
| `undirectedGraph.addEdge(someDirectedEdge)` | use an `UndirectedEdge` | It used to be accepted and silently mishandled: the adjacency was added, so `degree` counted it, while `edges` and `M` did not. |
| `MST.prim(traversable, start)` | `MST.prim(undirectedGraph, start)` | Prim needs an undirected graph; the signature now says so. |
| `ShortestPaths.dijkstra(traversable, start)` | `ShortestPaths.dijkstra(directedGraph, start)` | As above, for a directed graph. |
| `directedGraph.isConnected` / `.isBipartite` | `ConnectedComponents` (weak) or `Kosaraju` (strong) | They used to throw `UnsupportedOperationException`; now they are not declared for a digraph, so the compiler says so. From Java, they throw `GraphException`. |
| `visitor.core.Monoid` / `visitor.core.Zero` bounds | `cats.kernel.Monoid` | Same abstraction, with laws and standard instances. `identity` is called `empty`. A `Zero` bound becomes a `Monoid` bound. |
| Java: `Connectivity.create(…)` | `Connectivity.createLazy(…)` | The old name read as "the default one" when it is the *unoptimised* one. It now matches the Scala layer it delegates to, where the pair has always been `createLazy` and `createOptimized`. "Lazy" means without path compression, not lazily evaluated. |
| `import com.phasmidsoftware.visitor.core.given` for `Monoid[Double]` | delete the import | `cats-kernel` supplies it through the implicit scope. |

Unchanged, in case you expect otherwise: `Ordering` is still `scala.math.Ordering` rather than
`cats.kernel.Order`; `degree`, `maxDegree` and `meanDegree` are still undirected-only; and the Java
façade's class and method names are the same throughout, so Java code that compiled against 1.7.0
compiles against 1.8.0 unless it caught `UnsupportedOperationException` from the two predicates.

### Note on 1.7.0: `GraphException`

Up to 1.6.0 Gryphon had two identical `GraphException` case classes, `core.GraphException` and
`util.GraphException`. They were unrelated types, so catching one did not catch the other, and which one a
method threw was effectively arbitrary. From 1.7.0 `core.GraphException` is the only one, and
`util.GraphException` was a deprecated alias for it until 1.14.0, which removed the alias.

**Source compatible, at the time:** the old name still named the type, constructed the exception and worked
as a pattern, so existing code compiled unchanged — with a deprecation warning. That grace period ended in
1.14.0, which removed the alias (#160). Change the import to
`com.phasmidsoftware.gryphon.core.GraphException`.

**Not binary compatible:** a type alias is erased, so the class `com.phasmidsoftware.gryphon.util.GraphException`
is no longer in the jar. Code compiled against 1.6.0 or earlier must be recompiled. This is why 1.7.0 is a
minor release rather than a patch.

### Note on 1.7.0: `core.DAG` removed

The trait `com.phasmidsoftware.gryphon.core.DAG` has been removed. It extended the `DirectedGraph` case
class, so nothing could implement it — a case class may not extend another case class — and nothing in the
library referenced it. No working code can have depended on it, but it was a public type, so its removal is
listed here with the other binary-incompatible change above. For shortest paths in a DAG, use
`ShortestPaths.acyclic` — which was `AcyclicShortestPaths.shortestPaths` on the Scala side until 1.15.0.

---

## License

This project is licensed under the MIT License — see the
[LICENSE](LICENSE) file for details.

## Related Projects

- [Visitor](https://github.com/rchillyard/Visitor) — the typeclass-based
  graph traversal engine that Gryphon builds on
- [Number](https://github.com/rchillyard/Number) — complex number support
  (planned for a future quantum computing library)
- [TableParser](https://github.com/rchillyard/TableParser) — tabular data
  parsing used in Northeastern University coursework