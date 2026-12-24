/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.bench

import com.phasmidsoftware.gryphon.adjunct.DirectedGraph
import com.phasmidsoftware.gryphon.bench.RandomGraph.Density.MeanDegree
import com.phasmidsoftware.gryphon.core.{Directed, EdgeType, Triplet, Vertex}
import com.phasmidsoftware.gryphon.traverse.{DijkstraTraversal, ShortestPaths}
import java.nio.file.Paths
import jdk.jfr.{Configuration, Recording}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should
import scala.util.Random

/**
 * How does `ShortestPaths.dijkstra` scale? Run by hand: `sbt "Bench/testOnly *DijkstraBench"`.
 *
 * ==What it measures==
 *
 * Dijkstra on directed `G(n, p)` graphs from `RandomGraph.directed`, over a sweep of `n` at each
 * of a few mean out-degrees. These graphs have cycles, which is the case Dijkstra is for. The
 * `Scale` timing spec only ever ran it on DAGs, where `ShortestPaths.acyclic` is the right tool.
 *
 * For each graph it reports the median and minimum of several timed runs, taken after untimed
 * warm-up runs, and the median divided by `m log2 n`. A binary-heap Dijkstra is
 * `O((n + m) log n)`, so that last column should stay roughly flat as `n` grows. A column that
 * climbs with `n` is the shape #164 had, and is the thing to look for. The absolute figures
 * depend on the machine; the ratios between rows do not, much.
 *
 * Beside each Gryphon figure it reports the median time of `ArrayDijkstra` on the same graph, a
 * plain array-and-mutation implementation of the kind a Java student writes, and the ratio of
 * the two. The ratio is what Gryphon's abstractions cost, and its target is 1. Before timing,
 * the two are checked to find the same distances to the same vertices.
 *
 * It also reports how many vertices the run reached. A random digraph at low out-degree is not
 * strongly connected, so a run from a vertex that reaches only a handful of others would be
 * timing almost nothing. The start vertex is therefore the tail of the first edge, so it is
 * never isolated, and the reach is printed rather than assumed.
 *
 * ==Settings==
 *
 * Each can be set as a system property or as an environment variable, the property winning:
 *
 * | property         | environment      | default          |
 * |------------------|------------------|------------------|
 * | `bench.sizes`    | `BENCH_SIZES`    | `1000,4000,16000,64000` |
 * | `bench.degrees`  | `BENCH_DEGREES`  | `4,16`           |
 * | `bench.warmup`   | `BENCH_WARMUP`   | `5`              |
 * | `bench.reps`     | `BENCH_REPS`     | `7`              |
 * | `bench.goals`    | `BENCH_GOALS`    | `10`             |
 * | `bench.profile`  | `BENCH_PROFILE`  | `0` (seconds)    |
 * | `bench.jfr`      | `BENCH_JFR`      | none (a file)    |
 *
 * Bench forks its JVM, so `sbt -Dbench.sizes=...` does '''not''' reach it. Use an environment
 * variable, which the forked JVM inherits.
 *
 * ==Profiling==
 *
 * With `bench.profile` above zero, the sweep is replaced by a single graph (the largest size and
 * the first degree) on which Dijkstra runs in a loop for that many seconds. Graph generation and
 * warm-up happen before the loop, so a profile of the loop is Dijkstra and nothing else.
 *
 * With `bench.jfr` set as well, the spec itself records the loop with Java Flight Recorder's
 * `profile` settings and writes the recording to that file, relative to the project directory:
 *
 * {{{
 * BENCH_PROFILE=30 BENCH_SIZES=64000 BENCH_JFR=dijkstra.jfr sbt "Bench/testOnly *DijkstraBench"
 * }}}
 *
 * Open `dijkstra.jfr` in IntelliJ (it opens `.jfr` files directly) or JDK Mission Control, or
 * summarise it with `jfr print --events jdk.ExecutionSample dijkstra.jfr`. Alternatively, run
 * this class in IntelliJ with its profiler and `BENCH_PROFILE` in the run configuration; leave
 * `BENCH_JFR` unset then, since IntelliJ's profiler is itself a JFR or async-profiler session.
 *
 * ==Stopping at a goal (#249)==
 *
 * A second table compares `dijkstra` with `dijkstraUntil` on the same graphs. For each graph it picks
 * `bench.goals` goals at random from the vertices `dijkstra` reached, and reports the median time
 * of a full run, the median time of a run to one goal (averaged over the goals), the fraction of
 * the reached vertices that the goal-directed runs settled, and the ratio of the two times. For
 * random goals the fraction should be about a half, and the ratio about 2.
 *
 * ==Numbering the vertices (#235)==
 *
 * A third table times `DijkstraTraversal.run`, which traverses the graph's numbered vertices and
 * is what every `ShortestPaths` method uses, against `runDirect`, which traverses the vertices
 * themselves, keyed by hash, as every weighted traversal did before #235. It does so twice per
 * graph: with the generator's `Int` vertices, and with a copy whose vertices are renamed to
 * `String`s, the case numbering is mainly for. The gain column is direct over numbered.
 *
 * Nothing here is asserted except that every run reached the same vertices, and that the
 * baseline agrees with Gryphon: checks that the timings compare like with like, not performance
 * claims. See `src/bench/README.md`.
 */
class DijkstraBench extends AnyFlatSpec with should.Matchers:

  private def setting(name: String, default: String): String =
    sys.props.get(s"bench.$name")
            .orElse(sys.env.get(s"BENCH_${name.toUpperCase}"))
            .getOrElse(default)

  private def ints(name: String, default: String): Seq[Int] =
    setting(name, default).split(",").toSeq.map(_.trim.toInt)

  private val sizes: Seq[Int] = ints("sizes", "1000,4000,16000,64000")
  private val degrees: Seq[Int] = ints("degrees", "4,16")
  private val warmup: Int = setting("warmup", "5").toInt
  private val reps: Int = setting("reps", "7").toInt
  private val goalCount: Int = setting("goals", "10").toInt
  private val profileSeconds: Int = setting("profile", "0").toInt
  private val jfrFile: Option[String] = Some(setting("jfr", "")).filter(_.nonEmpty)

  /**
   * The seed for Dijkstra's own `Random`, which shuffles adjacency order. Pinned for the same
   * reason `RandomGraph` takes its `Random` without a default: #131.
   */
  private given Random = Random(42)

  private def graph(n: Int, d: Int): (DirectedGraph[Int, Double], Long) =
    val t0 = System.nanoTime()
    val g = RandomGraph.directed(n, MeanDegree(d), Random(n.toLong * 31 + d))
    (g, System.nanoTime() - t0)

  private def start(g: DirectedGraph[Int, Double]): Int = g.edges.iterator.next().white

  /** One Dijkstra run: elapsed nanoseconds and the number of vertices reached. */
  private def run(g: DirectedGraph[Int, Double], s: Int): (Long, Int) =
    val t0 = System.nanoTime()
    val result = ShortestPaths.dijkstra[Int, Double](g, s)
    val elapsed = System.nanoTime() - t0
    (elapsed, result.size)

  private def ms(ns: Long): Double = ns / 1e6

  behavior of "ShortestPaths.dijkstra on random digraphs"

  it should "report how it scales with n and density" in {
    // cancel rather than assume: assume prefixes its message with the failed condition, which
    // here reads as "0 was not greater than 0" -- true, and no help to anyone.
    if profileSeconds > 0 then cancel("BENCH_PROFILE is set, so the profiling loop runs instead")
    info(f"${"n"}%7s ${"d"}%3s ${"order"}%7s ${"edges"}%9s ${"reached"}%8s ${"gen ms"}%8s ${"median ms"}%10s ${"min ms"}%9s ${"ns/(m lg n)"}%12s ${"array ms"}%9s ${"ratio"}%6s")
    for d <- degrees; n <- sizes do
      val (g, genNs) = graph(n, d)
      val m = g.edges.size
      val s = start(g)
      val csr = ArrayDijkstra.csr(g, n)
      agreeOnDistances(g, csr, s)
      for _ <- 1 to warmup do
        run(g, s)
        runArray(csr, s)
      // Interleaved, so that a slow patch on the machine hits both sides rather than one.
      val (runs, arrayTimes) = (1 to reps).map(_ => (run(g, s), runArray(csr, s))).unzip
      val reached = runs.map(_._2).distinct
      reached.size shouldBe 1
      val times = runs.map(_._1).sorted
      val median = times(times.size / 2)
      val arrayMedian = arrayTimes.sorted.apply(arrayTimes.size / 2)
      val perEdge = median.toDouble / (m * (math.log(n) / math.log(2)))
      val ratio = median.toDouble / arrayMedian
      info(f"$n%7d $d%3d ${g.order}%7d $m%9d ${reached.head}%8d ${ms(genNs)}%8.0f ${ms(median)}%10.1f ${ms(times.head)}%9.1f $perEdge%12.1f ${ms(arrayMedian)}%9.2f $ratio%6.1f")
  }

  it should "report the saving from stopping at a goal (#249)" in {
    if profileSeconds > 0 then cancel("BENCH_PROFILE is set, so the profiling loop runs instead")
    info(f"${"n"}%7s ${"d"}%3s ${"reached"}%8s ${"full ms"}%9s ${"to-goal ms"}%11s ${"settled"}%8s ${"ratio"}%6s")
    for d <- degrees; n <- sizes do
      val (g, _) = graph(n, d)
      val s = start(g)
      val reachable = ShortestPaths.dijkstra[Int, Double](g, s).keySet.toVector.sorted
      val goals = Random(n.toLong * 37 + d).shuffle(reachable).take(goalCount)

      // Runs to every goal: mean nanoseconds and mean vertices settled, per goal.
      def toGoals(): (Double, Double) =
        val runs = goals.map(goal => runTo(g, s, goal))
        (runs.map(_._1).sum.toDouble / goals.size, runs.map(_._2).sum.toDouble / goals.size)

      for _ <- 1 to warmup do
        run(g, s)
        toGoals()
      // Interleaved, as in the first table.
      val (fulls, partials) = (1 to reps).map(_ => (run(g, s)._1, toGoals())).unzip
      val fullMedian = fulls.sorted.apply(fulls.size / 2)
      val goalMedian = partials.map(_._1).sorted.apply(partials.size / 2)
      val settled = partials.head._2 / reachable.size
      info(f"$n%7d $d%3d ${reachable.size}%8d ${ms(fullMedian)}%9.1f ${goalMedian / 1e6}%11.1f $settled%8.2f ${fullMedian / goalMedian}%6.1f")
  }

  it should "report the saving from numbering the vertices (#235)" in {
    if profileSeconds > 0 then cancel("BENCH_PROFILE is set, so the profiling loop runs instead")
    info(f"${"n"}%7s ${"d"}%3s ${"Int num ms"}%11s ${"direct ms"}%10s ${"gain"}%5s ${"String num ms"}%14s ${"direct ms"}%10s ${"gain"}%5s")
    for d <- degrees; n <- sizes do
      val (g, _) = graph(n, d)
      val s = start(g)
      val named = stringCopy(g)
      val (intNumbered, intDirect) = numberedAgainstDirect(g, s)
      val (stringNumbered, stringDirect) = numberedAgainstDirect(named, s"v$s")
      info(f"$n%7d $d%3d ${ms(intNumbered)}%11.1f ${ms(intDirect)}%10.1f ${intDirect.toDouble / intNumbered}%5.1f ${ms(stringNumbered)}%14.1f ${ms(stringDirect)}%10.1f ${stringDirect.toDouble / stringNumbered}%5.1f")
  }

  /**
   * Median times of Dijkstra over numbered vertices (`run`, which every `ShortestPaths` method
   * uses) and over the vertices themselves (`runDirect`), on one graph, interleaved.
   */
  private def numberedAgainstDirect[V](g: DirectedGraph[V, Double], s: V): (Long, Long) =
    val traversal = DijkstraTraversal[V, Double]()

    def time(f: => Any): Long =
      val t0 = System.nanoTime()
      val _ = f
      System.nanoTime() - t0

    for _ <- 1 to warmup do
      traversal.run(g)(s)
      traversal.runDirect(g)(s)
    val (numbered, direct) = (1 to reps).map(_ => (time(traversal.run(g)(s)), time(traversal.runDirect(g)(s)))).unzip
    (numbered.sorted.apply(numbered.size / 2), direct.sorted.apply(direct.size / 2))

  /** The same graph with each vertex `i` renamed `"vi"`: vertices that cannot be dense `Int`s. */
  private def stringCopy(g: DirectedGraph[Int, Double]): DirectedGraph[String, Double] =
    val triplets = g.edges.toSeq.map(e => Triplet[String, Double, EdgeType](s"v${e.white}", s"v${e.black}", Some(e.attribute), Directed))
    DirectedGraph.triplesToTryGraph[String, Double](Vertex.createWithSet)(triplets).get

  /** One `dijkstraUntil` run: elapsed nanoseconds and the number of vertices settled. */
  private def runTo(g: DirectedGraph[Int, Double], s: Int, goal: Int): (Long, Int) =
    val t0 = System.nanoTime()
    val result = ShortestPaths.dijkstraUntil[Int, Double](g, s, _ == goal)
    val elapsed = System.nanoTime() - t0
    (elapsed, result.size)

  /** One baseline run, in nanoseconds. */
  private def runArray(csr: ArrayDijkstra.Csr, s: Int): Long =
    val t0 = System.nanoTime()
    val _ = ArrayDijkstra.distances(csr, s)
    System.nanoTime() - t0

  /**
   * Checks, once per graph and untimed, that the baseline and Gryphon find the same shortest
   * distances to the same vertices. A baseline that was fast because it was wrong would make
   * every ratio in the table a lie, so this is the one assertion that earns its place here.
   *
   * Distances rather than trees: with equal-cost paths two correct searches may pick different
   * parents. The weights are continuous, so ties are vanishingly rare, but the check does not
   * depend on that. Gryphon's result is a parent map, so its distances are summed back along it.
   */
  private def agreeOnDistances(g: DirectedGraph[Int, Double], csr: ArrayDijkstra.Csr, s: Int): Unit =
    val result = ShortestPaths.dijkstra[Int, Double](g, s)
    val expected = ArrayDijkstra.distances(csr, s)
    val memo = scala.collection.mutable.Map(s -> 0.0)

    def distance(v: Int): Double =
      memo.getOrElseUpdate(v, result.vertexTraverse(v) match
        case Some(e) => distance(e.white) + e.attribute
        case None => Double.PositiveInfinity)

    val reachedByArray = expected.indices.filter(v => v != s && expected(v) < Double.PositiveInfinity).toSet
    (result.keySet - s) shouldBe reachedByArray
    for v <- reachedByArray do
      distance(v) shouldBe expected(v) +- (1e-9 * math.max(1.0, expected(v)))

  it should "run in a loop for a profiler, when bench.profile is set" in {
    if profileSeconds <= 0 then cancel("set BENCH_PROFILE to a number of seconds to run the profiling loop")
    val n = sizes.max
    val d = degrees.head
    val (g, genNs) = graph(n, d)
    val s = start(g)
    info(f"profiling: n = $n, d = $d, order = ${g.order}, edges = ${g.edges.size}, generated in ${ms(genNs)}%.0f ms")
    for _ <- 1 to warmup do run(g, s)
    // Started here rather than by a JVM flag so that the recording covers the loop alone: not sbt,
    // not the generator, not the warm-up. And a flag would have to reach a forked JVM, which from
    // the sbt command line means fighting `set` scoping for a custom configuration.
    val recording = jfrFile.map: file =>
      val r = Recording(Configuration.getConfiguration("profile"))
      r.setDestination(Paths.get(file).toAbsolutePath)
      r.start()
      r
    val deadline = System.nanoTime() + profileSeconds * 1000000000L
    // At least one run, so a deadline shorter than a single run still reports something.
    val runs = run(g, s) +: Iterator.continually(run(g, s)).takeWhile(_ => System.nanoTime() < deadline).toVector
    recording.foreach: r =>
      r.stop()
      r.close()
      info(s"flight recording written to ${r.getDestination}")
    val times = runs.map(_._1).sorted
    info(f"${runs.size} runs in $profileSeconds s, median ${ms(times(times.size / 2))}%.1f ms, reached ${runs.head._2}")
    runs.map(_._2).distinct.size shouldBe 1
  }
