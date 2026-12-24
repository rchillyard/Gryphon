/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse

import com.phasmidsoftware.gryphon.adjunct.DirectedGraph
import com.phasmidsoftware.gryphon.core.{AttributedDirectedEdge, Directed, EdgeType, TraversalResult, Triplet, Vertex}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * `ShortestPaths.dijkstraUntil` — issue #249.
 *
 * ==What is being claimed==
 *
 * The cost to the goal is exactly what `dijkstra` reports, for every goal, because the engine
 * stops after the goal is settled and a settled vertex has its final cost. That is the
 * correctness property, so it is checked against `dijkstra` over every reachable goal of several
 * random graphs.
 *
 * The reason to use it is that it settles less, so that is asserted too: never more than
 * `dijkstra`, and strictly less for a goal near the start.
 *
 * The weights are whole numbers, so that path costs add exactly and a difference in cost can only
 * be a difference in path.
 */
class DijkstraUntilSpec extends AnyFlatSpec with Matchers:

  given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering

  private def directed(ts: Seq[Triplet[Int, Double, EdgeType]]): DirectedGraph[Int, Double] =
    DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  private val Order = 80
  private val OutDegree = 4

  /** The vertex with an edge out to 0 but none in: never reachable from 0. */
  private val Unreachable = 999

  /**
   * A random digraph on `0 until Order`, each vertex with up to `OutDegree` edges to random
   * others, weighted 1 to 10. Plus `Unreachable -> 0`.
   *
   * Repeated draws of the same pair are dropped, because the graph builder rejects parallel edges.
   */
  private def randomGraph(seed: Int): DirectedGraph[Int, Double] =
    val r = Random(seed)
    val pairs = for
      v <- 0 until Order
      _ <- 0 until OutDegree
      w = r.nextInt(Order)
      if w != v
    yield (v, w)
    val ts = pairs.distinct.map((v, w) => Triplet[Int, Double, EdgeType](v, w, Some((1 + r.nextInt(10)).toDouble), Directed))
    directed(ts :+ Triplet[Int, Double, EdgeType](Unreachable, 0, Some(1.0), Directed))

  private def costOf(result: TraversalResult[Int, AttributedDirectedEdge[Int, Double]], target: Int): Double =
    TraversalResult.pathEdgesTo(result)(target).map(_.attribute).sum

  behavior of "ShortestPaths.dijkstraUntil"

  it should "find the same cost as dijkstra for every reachable goal" in {
    for seed <- 0 until 5 do
      given Random = Random(seed)

      val g = randomGraph(seed)
      val full = ShortestPaths.dijkstra[Int, Double](g, 0)
      full.keySet should not be empty
      for goal <- full.keySet do
        withClue(s"seed $seed, goal $goal: ") {
          costOf(ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == goal), goal) shouldBe costOf(full, goal)
        }
  }

  it should "settle no more vertices than dijkstra" in {
    given Random = Random(1)

    val g = randomGraph(1)
    val full = ShortestPaths.dijkstra[Int, Double](g, 0)
    for goal <- full.keySet do
      val partial = ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == goal)
      partial.keySet should contain(goal)
      partial.keySet.subsetOf(full.keySet) shouldBe true
  }

  it should "settle strictly fewer vertices than dijkstra for the nearest goal" in {
    given Random = Random(2)

    val g = randomGraph(2)
    val full = ShortestPaths.dijkstra[Int, Double](g, 0)
    val nearest = full.keySet.minBy(costOf(full, _))
    ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == nearest).size should be < full.size
  }

  it should "agree on cost with A* and a zero heuristic, which stops in the same place" in {
    given Random = Random(3)

    val g = randomGraph(3)
    for goal <- ShortestPaths.dijkstra[Int, Double](g, 0).keySet do
      costOf(ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == goal), goal) shouldBe
              costOf(ShortestPaths.aStar[Int, Double](g, 0, goal, _ => 0.0), goal)
  }

  // What the predicate adds over a single target: vertices are settled in order of cost, so the
  // first one to satisfy it is the nearest. The tree holds only settled vertices, so exactly one
  // of the targets is in it, and its cost is the least of theirs.
  it should "stop at the nearest of several targets" in {
    for seed <- 0 until 5 do
      given Random = Random(seed)

      val g = randomGraph(seed)
      val full = ShortestPaths.dijkstra[Int, Double](g, 0)
      val targets = Random(seed + 100).shuffle(full.keySet.toVector.sorted).take(5).toSet
      val partial = ShortestPaths.dijkstraUntil[Int, Double](g, 0, targets.contains)
      val reached = partial.keySet.intersect(targets)
      withClue(s"seed $seed: ") {
        reached.size shouldBe 1
        costOf(partial, reached.head) shouldBe targets.map(costOf(full, _)).min
      }
  }

  it should "stop immediately when the goal is the start" in {
    given Random = Random(4)

    ShortestPaths.dijkstraUntil[Int, Double](randomGraph(4), 0, _ == 0).keySet shouldBe empty
  }

  // The scaladoc says an unreachable goal gives the full tree, without the goal. Nothing stops
  // the traversal early, so it runs to exhaustion like dijkstra.
  it should "return the full tree, without the goal, when the goal is unreachable" in {
    given Random = Random(5)

    val g = randomGraph(5)
    val partial = ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == Unreachable)
    partial.keySet should not contain Unreachable
    partial.keySet shouldBe ShortestPaths.dijkstra[Int, Double](g, 0).keySet
  }

  // The cost is a property of the graph; which equal-cost path is reported is not, which is what
  // the `@note Result:` line claims and what a seed pins.
  it should "give one cost over many seeds, and repeat itself for one seed" in {
    val g = randomGraph(6)
    val goal =
      given Random = Random(0)
      ShortestPaths.dijkstra[Int, Double](g, 0).keySet.max
    val costs = (0 until 20).map { s =>
      given Random = Random(s)
      costOf(ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == goal), goal)
    }
    costs.distinct.size shouldBe 1

    def treeFor(seed: Int): String =
      given Random = Random(seed)
      TraversalResult.pathTo(ShortestPaths.dijkstraUntil[Int, Double](g, 0, _ == goal))(goal).mkString(",")

    treeFor(7) shouldBe treeFor(7)
  }
