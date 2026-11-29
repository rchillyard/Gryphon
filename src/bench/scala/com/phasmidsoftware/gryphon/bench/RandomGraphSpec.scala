/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.bench

import com.phasmidsoftware.gryphon.bench.RandomGraph.Density.{MeanDegree, Probability}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should
import scala.util.Random

/**
 * Tests for the generator itself. See #194.
 *
 * A generator is test-support code, and test-support code that nothing tests is how a utility
 * quietly starts lying — the copied `FP`/`TryUsing` utilities whose tests stayed behind are the
 * standing example. The Batagelj-Brandes skip walk in particular is not obviously correct by
 * reading: it produces the right edge *count* and the right *distribution* only if the geometric
 * skip and the row-advance agree, and an off-by-one in either would still yield a plausible-
 * looking graph. So the edge count is checked against its expectation, not merely for being
 * non-zero.
 *
 * These are quick: they run at a few hundred vertices, not the tens of thousands a benchmark
 * would use. They are here rather than in `src/test` so that the generator and its tests live
 * and move together.
 */
class RandomGraphSpec extends AnyFlatSpec with should.Matchers:

  // -------------------------------------------------------------------------
  // Density
  // -------------------------------------------------------------------------

  behavior of "Density"

  it should "convert mean degree to probability over n - 1 partners" in :
    MeanDegree(10).probability(1001) shouldBe 0.01 +- 1e-12
    Probability(0.25).probability(999) shouldBe 0.25

  it should "treat a degenerate vertex count as empty rather than dividing by zero" in :
    MeanDegree(3).probability(1) shouldBe 0.0
    MeanDegree(3).probability(0) shouldBe 0.0

  it should "reject a probability outside [0, 1]" in :
    an[IllegalArgumentException] should be thrownBy Probability(1.5).probability(10)
    an[IllegalArgumentException] should be thrownBy Probability(-0.1).probability(10)

  it should "reject a mean degree the vertex count cannot support" in :
    // 10 vertices give each at most 9 partners, so a mean degree of 20 is not a graph.
    an[IllegalArgumentException] should be thrownBy MeanDegree(20).probability(10)

  // -------------------------------------------------------------------------
  // Reproducibility -- the whole point of taking an explicit Random (#131)
  // -------------------------------------------------------------------------

  behavior of "reproducibility"

  it should "give the same graph from the same seed" in :
    val a = RandomGraph.undirected(300, MeanDegree(6), Random(42))
    val b = RandomGraph.undirected(300, MeanDegree(6), Random(42))
    a.order shouldBe b.order
    a.size shouldBe b.size
    a.edges.map(_.toString).toList shouldBe b.edges.map(_.toString).toList

  it should "give a different graph from a different seed" in :
    val a = RandomGraph.undirected(300, MeanDegree(6), Random(42))
    val b = RandomGraph.undirected(300, MeanDegree(6), Random(43))
    a.edges.map(_.toString).toList should not be b.edges.map(_.toString).toList

  // -------------------------------------------------------------------------
  // The skip walk produces the right number of edges
  // -------------------------------------------------------------------------

  behavior of "edge count"

  /** The mean edge count over `trials` seeds, so that one unlucky draw cannot fail the build. */
  private def meanSize(trials: Int)(f: Random => Int): Double =
    (1 to trials).map(s => f(Random(s)).toDouble).sum / trials

  it should "match p * n(n-1)/2 for an undirected graph" in :
    val n = 400
    val p = 0.02
    val expected = p * RandomGraph.candidateEdges(n, ordered = false)
    expected shouldBe 1596.0 +- 1e-9
    val actual = meanSize(20)(r => RandomGraph.undirected(n, Probability(p), r).size)
    // Over 20 seeds the standard error of the mean is under 9 edges, so 3% is many sigma.
    actual shouldBe expected +- (expected * 0.03)

  it should "match p * n(n-1) for a directed graph, the diagonal discarded" in :
    val n = 400
    val p = 0.02
    val expected = p * RandomGraph.candidateEdges(n, ordered = true)
    val actual = meanSize(20)(r => RandomGraph.directed(n, Probability(p), r).edges.size)
    actual shouldBe expected +- (expected * 0.03)

  it should "give a mean degree close to the one asked for" in :
    val n = 400
    val d = 8.0
    val actual = meanSize(20)(r => RandomGraph.undirected(n, MeanDegree(d), r).size)
    // Sum of degrees is twice the edge count, so mean degree is 2m/n.
    (2 * actual / n) shouldBe d +- (d * 0.03)

  // -------------------------------------------------------------------------
  // Degenerate densities, where the skip walk is bypassed entirely
  // -------------------------------------------------------------------------

  behavior of "degenerate densities"

  it should "produce no edges at p = 0" in :
    RandomGraph.undirected(50, Probability(0.0), Random(1)).size shouldBe 0
    RandomGraph.directed(50, Probability(0.0), Random(1)).edges.size shouldBe 0

  it should "produce the complete graph at p = 1" in :
    RandomGraph.undirected(8, Probability(1.0), Random(1)).size shouldBe 28 // 8 * 7 / 2
    RandomGraph.directed(8, Probability(1.0), Random(1)).edges.size shouldBe 56 // 8 * 7

  it should "produce nothing at all for fewer than two vertices" in :
    RandomGraph.undirected(1, Probability(1.0), Random(1)).size shouldBe 0
    RandomGraph.undirected(0, Probability(1.0), Random(1)).size shouldBe 0

  // -------------------------------------------------------------------------
  // Structure
  // -------------------------------------------------------------------------

  behavior of "structure"

  it should "never produce a self-loop in a directed graph" in :
    val g = RandomGraph.directed(200, MeanDegree(5), Random(7))
    g.edges.count(e => e.white == e.black) shouldBe 0

  it should "produce an acyclic graph from dag, by construction" in :
    // Not a sample: every edge runs from the lower-numbered vertex to the higher, so this holds
    // for every seed. Three are checked because a construction guarantee that failed on one seed
    // would not be a construction guarantee.
    for seed <- Seq(1, 2, 3) do
      val g = RandomGraph.dag(200, MeanDegree(6), Random(seed))
      g.edges.count(e => e.white >= e.black) shouldBe 0
      g.isCyclic shouldBe false

  it should "usually produce cycles in a directed graph of any density" in :
    // The counterpart to the above: `directed` makes no acyclicity promise, and at mean
    // out-degree 5 on 200 vertices a cycle is a near-certainty. This asserts that `dag`'s
    // guarantee comes from the construction and not from the graphs being too sparse to close.
    RandomGraph.directed(200, MeanDegree(5), Random(7)).isCyclic shouldBe true

  it should "not claim more vertices than it has edges for" in :
    // The documented wart: an isolated vertex appears in no triplet, so it is absent from the
    // graph. At mean degree 2 on 400 vertices the expected shortfall is 400 * exp(-2) ~ 54, so
    // this is not a hypothetical -- a benchmark that needs n exactly must read `order`.
    val g = RandomGraph.undirected(400, MeanDegree(2), Random(11))
    g.order should be <= 400
    g.order should be > 300
