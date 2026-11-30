/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.TraversalResult

import cats.kernel.Monoid
import com.phasmidsoftware.gryphon.adjunct.DirectedGraph
import com.phasmidsoftware.gryphon.core.{Directed, EdgeType, Triplet, Vertex}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * The order-taking overloads on the acyclic shortest-paths methods — issue #158.
 *
 * ==What #158 was==
 *
 * `ShortestPaths.acyclic` relaxes in `DirectedGraph.topologicalOrder`, a memoized `lazy val`.
 * That order is what decides which of several equal-cost paths is reported, and a `lazy val`
 * takes no `using` clause, so no seed could reach it: the answer was stable for one graph
 * instance and arbitrary across instances, with no way to pin it.
 *
 * The fix is not a `Random` — #154 considered one and it would have decided nothing, since the
 * only order a generator reaches inside the algorithm is provably inert. It is to take the
 * '''order itself''', which is the thing that actually decides the answer.
 *
 * ==What has to be true for that to be worth anything==
 *
 * Three things, and all three are asserted below rather than argued:
 *
 *   1. The order genuinely changes the answer. If two valid topological orders gave the same
 *      predecessors, the parameter would be decoration.
 *   2. Supplying an order makes the result reproducible, where the cached form could not be.
 *   3. An order that is not topological is rejected, rather than silently producing a wrong
 *      answer — which is what an unchecked bad order would do, since the relaxation would read a
 *      vertex before its predecessors were final.
 */
class AcyclicOrderSpec extends AnyFlatSpec with Matchers:

  given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

  // The order-taking overloads REQUIRE a generator since #184 -- they do not default one, because
  // a form whose purpose is reproducibility should not fall back on something its caller cannot
  // reach. These tests are about the ORDER, so they hold the generator still; the parallel-edge
  // tests at the end shadow this with their own.
  given Random = Random(0)

  private def directed(ts: Seq[Triplet[Int, Double, EdgeType]]): DirectedGraph[Int, Double] =
    DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  /**
   * A diamond with two equal-cost routes to vertex 3, each costing 2.0.
   *
   * This is the shape the whole issue is about. Which of `1 -> 3` and `2 -> 3` is recorded
   * depends entirely on which of 1 and 2 is relaxed first, which is a property of the
   * topological order and of nothing else. A graph without a tie would prove nothing here.
   */
  private def diamond: DirectedGraph[Int, Double] = directed(Seq(
    Triplet(0, 1, Some(1.0), Directed),
    Triplet(0, 2, Some(1.0), Directed),
    Triplet(1, 3, Some(1.0), Directed),
    Triplet(2, 3, Some(1.0), Directed)))

  // A fixed generator, so these tests isolate the ORDER's effect. #184 showed the edge order
  // within a vertex matters too; the parallel-edge tests at the end are about that half.
  private def predecessorOf3(g: DirectedGraph[Int, Double], order: Seq[Int]): String =
    ShortestPaths.acyclic[Int, Double](g, 0, order).vertexTraverse(3).toString

  behavior of "ShortestPaths.acyclic with a supplied order"

  // (1) Without this the parameter would be decoration: both orders are valid topological orders
  // of the same graph, and they disagree about the answer. That disagreement IS issue #158.
  it should "let the order decide which equal-cost predecessor is recorded" in {
    val g = diamond
    predecessorOf3(g, Seq(0, 1, 2, 3)) should not be predecessorOf3(g, Seq(0, 2, 1, 3))
  }

  // ... while the cost, which is what most callers assert on, is the same either way.
  it should "give the same cost whichever order is used" in {
    val g = diamond
    val a = ShortestPaths.acyclic[Int, Double](g, 0, Seq(0, 1, 2, 3))
    val b = ShortestPaths.acyclic[Int, Double](g, 0, Seq(0, 2, 1, 3))
    TraversalResult.pathEdgesTo(a)(3).map(_.attribute).sum shouldBe
            TraversalResult.pathEdgesTo(b)(3).map(_.attribute).sum +- 1e-9
  }

  // (2) The payoff. A seeded TopologicalSort.sort produces a reproducible order, and the order
  // carries that reproducibility into the shortest-path tree -- which the two-argument form
  // cannot do, because no seed reaches the memoized order it uses.
  it should "be reproducible when the order comes from a seeded TopologicalSort" in {
    val g = diamond

    def treeFor(seed: Int): String =
      given Random = Random(seed)
      val order = TopologicalSort.sort(g).getOrElse(fail("diamond is a DAG"))
      predecessorOf3(g, order)

    treeFor(11) shouldBe treeFor(11)
    treeFor(11) shouldBe treeFor(11) // and again: memoization is not doing this for us

    // Non-vacuity: the seed has to be making a real choice, or the line above would hold just as
    // well on an implementation that ignored it.
    (0 until 40).map(treeFor).distinct.size should be > 1
  }

  it should "agree with the cached form when given the graph's own order" in {
    val g = diamond
    val cached = g.topologicalOrder.getOrElse(fail("diamond is a DAG"))
    ShortestPaths.acyclic[Int, Double](g, 0, cached).map shouldBe
            ShortestPaths.acyclic[Int, Double](g, 0).map
  }

  it should "work for longestAcyclic too" in {
    val g = diamond
    val order = Seq(0, 1, 2, 3)
    val longest = ShortestPaths.longestAcyclic[Int, Double](g, 0, order)
    TraversalResult.pathEdgesTo(longest)(3).map(_.attribute).sum shouldBe 2.0 +- 1e-9
  }

  // ---------------------------------------------------------------------------
  // (3) Validation
  // ---------------------------------------------------------------------------

  // An unchecked bad order does not throw by itself -- the relaxation simply reads a vertex
  // before its predecessors are final and returns a wrong answer. That is the failure mode the
  // check exists to convert into an exception, and #162 is the counter-example where the
  // equivalent check was too expensive to make.
  it should "reject an order that is not topological" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](diamond, 0, Seq(3, 1, 2, 0))
    thrown.getMessage should include("not topological")
  }

  it should "reject an order that omits a vertex" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](diamond, 0, Seq(0, 1, 2))
    thrown.getMessage should include("every vertex exactly once")
  }

  it should "reject an order that repeats a vertex" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](diamond, 0, Seq(0, 1, 1, 2, 3))
    thrown.getMessage should include("repeats a vertex")
  }

  it should "reject an order containing a vertex the graph does not have" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](diamond, 0, Seq(0, 1, 2, 99))
    thrown.getMessage should include("every vertex exactly once")
  }

  // ---------------------------------------------------------------------------
  // The Either-taking overload — issue #188
  // ---------------------------------------------------------------------------

  /**
   * A directed triangle: `TopologicalSort.sort` returns a `Left` for this, and nothing else here
   * does.
   */
  private def triangle: DirectedGraph[Int, Double] = directed(Seq(
    Triplet(0, 1, Some(1.0), Directed),
    Triplet(1, 2, Some(1.0), Directed),
    Triplet(2, 0, Some(1.0), Directed)))

  behavior of "ShortestPaths.acyclic taking the sort result directly"

  // The point of the overload: the call that used to need `.get` now needs nothing. If this
  // compiles at all, #188's wart is gone -- but assert the answer too, or an overload that
  // quietly did something else would pass.
  // ONE call to sort, reused. Two calls would not do: the generator in scope is mutable, so a
  // second call draws different numbers and can return a different -- equally valid -- order,
  // which on the diamond means a different recorded predecessor for 3. That is the first
  // assertion in this file, and it bites here.
  it should "agree with the order-taking form on a DAG" in {
    val g = diamond
    val sorted = TopologicalSort.sort(g)
    val order = sorted.getOrElse(fail("diamond is a DAG"))
    ShortestPaths.acyclic[Int, Double](g, 0, sorted).map shouldBe
            ShortestPaths.acyclic[Int, Double](g, 0, order).map
  }

  // The reason `.toOption` was the wrong conversion: it discards the cycle, leaving the caller
  // with an empty NoSuchElementException on the one graph whose failure most needs explaining.
  // Here the cycle reaches the message.
  it should "throw naming the cycle when the sort found one" in {
    val g = triangle
    val cycle = TopologicalSort.findCycle(g).getOrElse(fail("the triangle is cyclic"))

    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](g, 0, TopologicalSort.sort(g))
    thrown.getMessage should include("contains a cycle")
    cycle.vertices.foreach(v => thrown.getMessage should include(v.toString))
  }

  // The same IllegalArgumentException the two-argument form throws, so a caller catching one
  // catches both -- it is the message that improves, not the type.
  it should "throw the same exception type as the two-argument form" in {
    val g = triangle
    val fromCached = the[IllegalArgumentException] thrownBy ShortestPaths.acyclic[Int, Double](g, 0)
    val fromEither = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](g, 0, TopologicalSort.sort(g))
    fromCached.getMessage should include("contains a cycle")
    fromEither.getMessage should include("contains a cycle")
  }

  // A Right built by hand, rather than by sort, is honoured: the overload unwraps, it does not
  // re-derive.
  it should "accept a Right the caller built itself" in {
    val g = diamond
    ShortestPaths.acyclic[Int, Double](g, 0, Right(Seq(0, 1, 2, 3))).map shouldBe
            ShortestPaths.acyclic[Int, Double](g, 0, Seq(0, 1, 2, 3)).map
  }

  // ... and a Right that is not topological is still rejected by the existing check, which the
  // overload delegates to rather than duplicating.
  it should "still reject a Right that is not a topological order" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.acyclic[Int, Double](diamond, 0, Right(Seq(3, 1, 2, 0)))
    thrown.getMessage should include("not topological")
  }

  it should "work for longestAcyclic too" in {
    val g = diamond
    val sorted = TopologicalSort.sort(g)
    val order = sorted.getOrElse(fail("diamond is a DAG"))
    ShortestPaths.longestAcyclic[Int, Double](g, 0, sorted).map shouldBe
            ShortestPaths.longestAcyclic[Int, Double](g, 0, order).map
  }

  it should "name the cycle from longestAcyclic as well" in {
    val thrown = the[IllegalArgumentException] thrownBy
            ShortestPaths.longestAcyclic[Int, Double](triangle, 0, TopologicalSort.sort(triangle))
    thrown.getMessage should include("longestAcyclic")
    thrown.getMessage should include("contains a cycle")
  }

  // ---------------------------------------------------------------------------
  // The OTHER order, which #158 missed and #184 corrects
  // ---------------------------------------------------------------------------

  /**
    * A cost whose `Ordering` ignores `tag`, so two parallel edges can tie on cost and still be
    * told apart in the result.
    *
    * With plain `Double` they would be equal objects and any variation would be invisible, which
    * is exactly why this went unnoticed: the original measurement used a diamond, which has no
    * parallel edges at all, so no seed could have changed its answer. A fixture that cannot vary
    * proves nothing.
    */
  case class Cost(amount: Double, tag: String)

  private given Monoid[Cost] with
    def empty: Cost = Cost(0.0, "")

    def combine(x: Cost, y: Cost): Cost = Cost(x.amount + y.amount, x.tag + y.tag)

  private given Ordering[Cost] = Ordering.by(_.amount)

  /** Two parallel 0 -> 1 edges of equal cost, distinguishable only by their tag. */
  private def parallelEdges: DirectedGraph[Int, Cost] =
    val ts: Seq[Triplet[Int, Cost, EdgeType]] = Seq(
      Triplet(0, 1, Some(Cost(1.0, "a")), Directed),
      Triplet(0, 1, Some(Cost(1.0, "b")), Directed),
      Triplet(1, 2, Some(Cost(1.0, "c")), Directed))
    DirectedGraph.triplesToTryGraph[Int, Cost](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[Int, Cost] @unchecked) => g
      case other => fail(s"construction failed: $other")

  behavior of "the edge order within a vertex"

  // The premise everything rested on. Four places in the library said parallel edges could not
  // be built, citing #57 -- which is about triplet orientation and adjacency counts.
  it should "be buildable at all: fromTriplets does NOT refuse parallel edges" in {
    val g = parallelEdges
    g.order shouldBe 3
    g.size shouldBe 3 // both 0 -> 1 edges survive, so the forest bound is exceeded
  }

  // The correction itself. With the topological order held FIXED, the answer still varies --
  // so the order parameter #158 added was never going to be sufficient on its own.
  it should "reach the recorded predecessor, with the topological order held fixed" in {
    val g = parallelEdges
    val order = g.topologicalOrder.getOrElse(fail("this is a DAG"))

    def tagFor(seed: Int): String =
      given Random = Random(seed)
      ShortestPaths.acyclic[Int, Cost](g, 0, order).vertexTraverse(1).map(_.attribute.tag).toString

    (0 until 40).map(tagFor).distinct.size should be > 1
  }

  // ... and a seed pins it, which is the whole point of the parameter.
  it should "be pinned by a seed, given the same order" in {
    val g = parallelEdges
    val order = g.topologicalOrder.getOrElse(fail("this is a DAG"))

    def tagFor(seed: Int): String =
      given Random = Random(seed)
      ShortestPaths.acyclic[Int, Cost](g, 0, order).vertexTraverse(1).map(_.attribute.tag).toString

    (0 until 10).foreach(s => tagFor(s) shouldBe tagFor(s))
  }

  // The cost is still invariant, which is what most callers assert on and what was never at risk.
  it should "leave the cost alone whatever the seed" in {
    val g = parallelEdges
    val order = g.topologicalOrder.getOrElse(fail("this is a DAG"))
    val costs = (0 until 40).map { s =>
      given Random = Random(s)
      TraversalResult.pathEdgesTo(ShortestPaths.acyclic[Int, Cost](g, 0, order))(2).map(_.attribute.amount).sum
    }
    costs.distinct shouldBe Seq(2.0)
  }
