# Why Gryphon is slower than hand-written Java

*December 2026, as of Gryphon 1.17.4 and Visitor 1.12.1.*

People often say that functional programming is slow. Our usual reply is that it is slow only when
immutable structures are used where mutable ones would do better. This note asks whether that reply
explains the gap between Gryphon and a hand-written Java Dijkstra, and finds that, by now, it
mostly does not. The cost that remains comes from **generality on an erased JVM, and from doing
more work per query**, not from immutability.

## The measurements

These come from a Java user's benchmark, which runs a hand-written heap Dijkstra and Gryphon's Java
façade on the same randomly generated graphs. It uses 100 to 5000 vertices at average degree 4, 10
or 30, with 30 queries from one source per batch. The benchmark ran on one exclusive node of
Northeastern's explorer cluster: five runs per version, in alternating (ABBA) order, each a fresh
JVM with a fixed 4 GB heap.

| job | node | comparison | Dijkstra | A* | Gryphon Dijkstra ÷ heap |
|---|---|---|---|---|---|
| 12769671 | Xeon E5-2680 v4 | 1.17.1 → 1.17.2 | 10–38% faster | 2–29% faster | 10–13× |
| 12781871 | Xeon Platinum 8276 | 1.17.2 → 1.17.4 | flat (0.92–1.07×) | flat (0.96–1.07×) | 10–13× |

The two jobs ran on different nodes, so only the ratios *within* each job can be compared. In
both, the first configuration (100 vertices, degree 4) measures JIT warm-up rather than the code.

1.17.4 made no difference here, as expected. The benchmark's vertices are `String`s, so the dense
array path (#242) never applies, and the stamped visited set alone gains too little to measure.

## The Java code is less "mutable" than it looks

The hand-written heap Dijkstra keeps distances in a `HashMap<String, Integer>`, and predecessors in
a `HashMap<String, String>`. These are boxed values with hashed `String` keys, the same kind of
lookup that dominates Gryphon's profiles. Its priority queue is an `ArrayList` of entries with lazy
deletion.

Gryphon's working state, meanwhile, is now mutable:

- Visitor 1.12.0's rerooting indexed heap replaced the immutable priority queue.
- `CheapestEdges` (#233) replaced the immutable best-cost and predecessor maps.
- Visitor 1.12.1's stamped visited set (Visitor#71) replaced the immutable visited set.
- `SettledExpansion` (#231) walks each adjacency list once, not twice.

The costs that came from immutability were real, and they are mostly gone; that is where the
1.17.1 → 1.17.2 gains came from. Yet the gap is still about 10×.

## Where the rest goes

### 1. Different work, perhaps 2× of the 10×

- **Gryphon's `dijkstra` computes every destination, every time.** The façade call
  `ShortestPaths.dijkstra(graph, start)` takes no goal, so it settles the whole graph. The Java
  code stops when it pops the target, which for a random goal is about half-way on average. The
  A* figures support this: A* also stops at the goal, and its gap to heap is 6–10×, against
  10–13× for Dijkstra.
- **The façade copies the whole result for every query.** `edgeResultToJavaMap` builds a
  `LinkedHashMap` holding a new `WeightedEdge` for every vertex. The Java code builds only the
  path.
- **The weights are `Double`, not `int`.** Each path-cost addition goes through
  `Monoid[Double].combine` and produces a boxed `java.lang.Double`. Each comparison goes through
  `Ordering[Double]`, a virtual call on boxed values. The Java code does primitive `int`
  arithmetic.

### 2. The cost of generality, which is most of it

For each edge it relaxes, the Java code does one `HashMap.get`, and when the edge improves a
distance, two `put`s and one heap insertion. The code is monomorphic in `String` and `int`, and
the JIT inlines all of it.

Gryphon passes through four layers: the façade, then `ShortestPaths`, then `WeightedTraversal`,
then Visitor's engine. That engine is parameterised over the vertex type, the edge type, the cost
monoid, the ordering and the frontier. Each edge costs an edge object from `Neighbours`, a visited
check, a `CheapestEdges` lookup, a boxed `combine` and a boxed `compare`, a queue-index lookup, and
a few `Option`s and closures.

Two properties of the JVM make this worse than it looks:

- **Erasure, and no specialisation.** `V` and `E` become `Object` throughout, so boxing is
  structural. Scala 3 erases generics and has no specialisation, so an `AnyVal` bound would not
  help.
- **Profile pollution.** The same engine code serves BFS, DFS, Dijkstra, Prim and A*, so its call
  sites see many receiver types. The JIT cannot inline them, and without inlining, escape analysis
  cannot remove the small allocations either.

None of this is FP. A generic Java graph library written the same way would pay much the same
price. A Scala Dijkstra written like the hand-written Java, with concrete types, would run like
the Java.

## The refutation, restated

FP's answer to performance has always been **a pure interface with local mutation inside**. Haskell
does this with `ST`, and Scala's collections do it with builders. Gryphon now does too:
`TraversalResult` is immutable, while the traversal's working state is mutable and never escapes.

What remains is the cost of abstraction: how much generality the inner loop carries. A language
with specialisation could keep the generality and shed most of that cost, as Rust and C++ can, and
perhaps the JVM one day with Valhalla's value types. Today's JVM cannot.

## What would close the gap

These are tracked as the sub-issues of #248, roughly in order of payoff for effort:

1. **Stop at the goal (#249).** `ShortestPaths.dijkstraUntil` (Scala and Java) stops once a vertex
   satisfying a goal predicate is settled. `DijkstraBench`'s second table measures it. For random goals on random digraphs it
   settles 34–60% of the vertices `dijkstra` reaches, and runs 1.6–2.9 times faster (laptop,
   1k–16k vertices).
2. **Don't copy the result (#250).** The façade could return a read-only view over
   `TraversalResult` instead of copying it into a new map.
3. **Number the vertices (#235).** A weighted traversal now numbers the vertices once, lazily,
   and runs on the numbers, so arrays replace hashing for any vertex type, not only densely
   numbered `Int`s (#242, Visitor#72). `DijkstraBench`'s third table compares it with the old
   vertex-keyed path, still available as `runDirect`: it is 1.2–1.8 times faster, for `Int` and
   `String` vertices alike (laptop, 1k–64k vertices). A profile at 64k vertices and degree 16
   shows hash lookups all but gone; what remains is the priority queue, tuple and `Option`
   allocation, boxing, and building the immutable result map.
4. **A primitive cost path for `Double` (#251).** A `CheapestEdges` backed by a `double[]`,
   selected by a given when `E` is `Double`, would remove the boxed `combine` and `compare`.

## The engine on its own

`DijkstraBench` is Scala only. It times `ShortestPaths.dijkstra` against `ArrayDijkstra`, an array
baseline, on the same graph, and both compute the full tree. Items 1 and 2 above therefore do not
affect its ratio; what it measures is the engine.

On a laptop, with Gryphon 1.17.4, that ratio is still **10–34x**, on graphs of 1k–16k vertices
with mean out-degree 4 and 16. These graphs have densely numbered `Int` vertices, so #242's
array-backed queue index and visited set are already in use. That supports the argument above:
most of the gap is the cost of generality, and a Scala-only comparison shows it as clearly as the
Java one does.

## Not yet measured

The breakdown above comes from reading both implementations and from profiles, not from timing
each factor. The cost of not stopping at the goal is now measured (item 1). The cost of the
façade's result conversion is not; a façade-level run with and without the copy would measure it.
