# Benchmarks

Measurements, run by hand: `sbt Bench/test`.

See issue #194. This configuration exists because #192 — hoisting the union-find roots out of
Borůvka's per-round scan — was justified by a measurement written in a throwaway clone and deleted
afterwards. The release note records the conclusion; nothing recorded the experiment, so the
numbers could not be reproduced from this repository. The same was true of the #75 baseline.

## What belongs here, and what belongs in `Scale`

|  | `src/it` (`sbt Scale/test`) | `src/bench` (`sbt Bench/test`) |
|---|---|---|
| asks | is it still correct at 1000 vertices? | how long does it take, and why? |
| asserts | yes, strictly | almost nothing |
| runs in CI | every build | never |
| graphs | four fixed `.graph` fixtures | generated, any size |

A benchmark must **not** run in CI: a timing taken in a shared CircleCI container measures the
container. But it is **compiled** in CI — `.circleci/config.yml` adds `Bench/compile` to its
Compile step — because code behind `-Werror` that nothing compiles rots. That is the answer to the
objection recorded in `src/it/resources/scale/README.md`, that a build task nothing invokes is a
liability: the compiler invokes this on every build even though the benchmarks are run by hand.

If a measurement turns into a *guarantee* — something that must keep holding — it does not belong
here. Give it an assertion and move it to `src/test` or `src/it`.

## `RandomGraph`

An Erdős–Rényi generator, `G(n, p)`, parameterised either way round:

```scala
RandomGraph.undirected(1000, MeanDegree(14), Random(42))
RandomGraph.directed  (1000, Probability(0.01), Random(42))
RandomGraph.dag       (1000, MeanDegree(14), Random(42))
```

Three things about it are deliberate and easy to get wrong:

**It does not guarantee a connected graph.** This is not the generator behind the `Scale`
fixtures. That one — a Python script in `src/it/resources/scale/README.md` — builds a spanning
tree or spanning path first and *then* adds random edges, so connectivity and acyclicity hold by
construction. It exists that way so a test asserting `isConnected` checks the library rather than
the generator's luck. Both generators should stay; they answer different questions. Use this one
to see how an algorithm scales, not to mint a fixture some test then assumes is connected.

**`MeanDegree` means out-degree for `directed`, and total degree for `undirected` and `dag`.**
A digraph has `n(n-1)` candidate edges where the other two have `n(n-1)/2`, so the same `d` gives
twice the total degree. The enum exists partly to put that conversion in one place.

**Isolated vertices are dropped, so `order` can be less than `n`.** A graph is assembled from
triplets and a vertex that drew no edge appears in none of them; `Graph.addVertex` returns
`Graph[V]` rather than the subtype, so they cannot be put back without a cast. The expected
shortfall is `n·exp(-d)`: negligible at mean degree 10 (0.05 vertices at n = 1000), emphatically
not at mean degree 2 (135). A benchmark whose `n` must be exact should read `order` and report it.

Edge selection is Batagelj–Brandes, which draws a geometric skip between present edges and so
costs `O(n + m)` rather than testing all `O(n²)` candidate pairs. That is what makes `n` in the
tens of thousands usable. `RandomGraphSpec` checks the resulting edge count against its
expectation over twenty seeds, because an off-by-one in the skip walk would still produce a
plausible-looking graph.

`Random` is an explicit parameter with **no default**, deliberately: #131 was exactly a
`using random: Random = Random()` falling silently to its default where the caller believed they
had pinned a seed.

## `DijkstraBench`

`sbt "Bench/testOnly *DijkstraBench"` times `ShortestPaths.dijkstra` on `RandomGraph.directed`
graphs over a sweep of `n` (default 1k to 64k) at mean out-degrees 4 and 16: warm-up runs first,
then the median and minimum of several timed runs, and the median over `m log2 n`. That last
column should stay roughly flat for an `O((n + m) log n)` Dijkstra; one that climbs with `n` is
the shape #164 had. The full default sweep takes about two minutes.

Beside each row it times `ArrayDijkstra` on the same graph and prints the ratio. That is a
deliberately un-idiomatic baseline: compressed sparse row arrays, an indexed binary heap with
`decreaseKey`, primitives and mutation throughout, the program a competent Java student writes.
The ratio is therefore what Gryphon's abstractions cost on that graph, and its target is 1.
Before timing, the spec checks that the two find the same distances to the same vertices, so a
ratio can never come from a baseline that is fast because it is wrong. `ArrayDijkstra` is a
yardstick and not a library algorithm: it handles `Int` vertices from 0 and `Double` weights
only, and it must not migrate to `src/main`.

A second table (#249) compares `dijkstra` with `dijkstraUntil` on the same graphs, over
`BENCH_GOALS` goals (default 10) drawn at random from the vertices `dijkstra` reached. It reports
the fraction of those vertices the goal-directed runs settled, and the ratio of the two times. For
random goals both should be about a half and 2. `ArrayDijkstra` is not in this table: it has no
goal, and the first table already measures the engine against it.

A third table (#235) times `DijkstraTraversal.run`, which numbers the vertices, against
`runDirect`, which keys the traversal by the vertices themselves, on the same graph with `Int`
vertices and again with each vertex renamed to a `String`. It reports both medians and their
ratio, the saving from numbering. On a laptop that ratio is 1.2–1.8 for both vertex types.

Settings are environment variables, because Bench forks its JVM and `sbt -D...` does not reach
it: `BENCH_SIZES`, `BENCH_DEGREES`, `BENCH_WARMUP`, `BENCH_REPS`, `BENCH_GOALS`.

**To profile it**, set `BENCH_PROFILE` to a number of seconds: the sweep is replaced by one graph
on which Dijkstra runs in a loop, after generation and warm-up, so the profile is Dijkstra alone.
Add `BENCH_JFR` and the spec records that loop with Flight Recorder itself:

```bash
BENCH_PROFILE=30 BENCH_SIZES=64000 BENCH_JFR=dijkstra.jfr sbt "Bench/testOnly *DijkstraBench"
```

Open the `.jfr` in IntelliJ or JDK Mission Control. Or run the class under IntelliJ's profiler
with `BENCH_PROFILE` in the run configuration, and `BENCH_JFR` unset.
