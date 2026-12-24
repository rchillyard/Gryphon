/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import com.phasmidsoftware.gryphon.core.{Directed, Edge, EdgeType, GraphException, Triplet, TraversalResult, Undirected, Vertex}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * A weighted traversal has two forms (#235): `run`, over the graph's numbered vertices, and
 * `runDirect`, over the vertices themselves, as every weighted traversal worked before. The direct
 * form is the reference, so each algorithm is run both ways on the same graph and the answers
 * compared.
 *
 * The weights are random doubles, so no two paths cost the same and each answer is unique: the two
 * forms must then agree on the whole tree, not only on its costs, although they draw adjacencies
 * in different orders. Each comparison is made on `Int` vertices and on `String` vertices, since
 * the second, which Visitor's dense identity could not reach before #235, is what numbering is for.
 */
class NumberedTraversalSpec extends AnyFlatSpec with Matchers:

  behavior of "WeightedTraversal.run, against runDirect"

  it should "find the same shortest-path tree with Dijkstra" in {
    for seed <- 0 until 5 do
      agree(seeded(seed)(DijkstraTraversal[Int, Double]().run(directed(edges(seed)))(0)),
        seeded(seed)(DijkstraTraversal[Int, Double]().runDirect(directed(edges(seed)))(0)))
      agree(seeded(seed)(DijkstraTraversal[String, Double]().run(directed(named(edges(seed))))("v0")),
        seeded(seed)(DijkstraTraversal[String, Double]().runDirect(directed(named(edges(seed))))("v0")))
  }

  it should "stop at the same vertex with the same partial tree with the goal-directed Dijkstra" in {
    for seed <- 0 until 5 do
      val goal: Int => Boolean = v => v % 17 == 16
      agree(seeded(seed)(GoalDijkstraTraversal[Int, Double](goal).run(directed(edges(seed)))(0)),
        seeded(seed)(GoalDijkstraTraversal[Int, Double](goal).runDirect(directed(edges(seed)))(0)))
  }

  it should "find the same path with A*" in {
    for seed <- 0 until 5 do
      val h: String => Double = _ => 0.0
      val goal = s"v${n - 1}"
      val numbered = seeded(seed)(AStarTraversal[String, Double](goal, h).run(directed(named(edges(seed))))("v0"))
      val direct = seeded(seed)(AStarTraversal[String, Double](goal, h).runDirect(directed(named(edges(seed))))("v0"))
      TraversalResult.pathTo(numbered)(goal) shouldBe TraversalResult.pathTo(direct)(goal)
  }

  it should "find the same minimum spanning tree with Prim, on undirected edges" in {
    for seed <- 0 until 5 do
      val ts = edges(seed).map(t => t.copy[Int, Double, EdgeType](edgeType = Undirected))
      val numbered = seeded(seed)(PrimTraversal[Int, Double]().run(undirected(ts))(0))
      val direct = seeded(seed)(PrimTraversal[Int, Double]().runDirect(undirected(ts))(0))
      numbered.keySet shouldBe direct.keySet
      for v <- numbered.keySet do
        endsAndWeight(numbered.vertexTraverse(v)) shouldBe endsAndWeight(direct.vertexTraverse(v))
  }

  it should "refuse a start vertex that is not in the graph" in {
    a[GraphException] should be thrownBy seeded(0)(DijkstraTraversal[Int, Double]().run(directed(edges(0)))(-1))
  }

  // -----------------------------------------------------------------------
  // Fixtures
  // -----------------------------------------------------------------------

  private val n = 200

  /** Run `f` with a generator of its own, seeded, as the traversals take one. */
  private def seeded[A](seed: Int)(f: Random ?=> A): A = f(using Random(seed))

  /** The two trees have the same vertices, and the same incoming edge for each. */
  private def agree[V](numbered: TraversalResult[V, ? <: Edge[V, Double]], direct: TraversalResult[V, ? <: Edge[V, Double]]): Unit =
    numbered.keySet should not be empty
    numbered.keySet shouldBe direct.keySet
    for v <- numbered.keySet do
      numbered.vertexTraverse(v).map(e => (e.white, e.black, e.attribute)) shouldBe direct.vertexTraverse(v).map(e => (e.white, e.black, e.attribute))

  /** An undirected edge's ends, unordered, and its weight. */
  private def endsAndWeight(e: Option[Edge[Int, Double]]): Option[(Set[Int], Double)] =
    e.map(x => (Set(x.white, x.black), x.attribute))

  /**
   * A connected random graph on 0 … n-1: a ring, so everything is reachable, and random chords.
   * Weights are random doubles, so ties do not occur. Pairs drawn twice are dropped, since the
   * graph builder refuses identical triplets (#253) and a parallel arc would add nothing here.
   */
  private def edges(seed: Int): Seq[Triplet[Int, Double, EdgeType]] =
    val random = Random(seed + 1000)
    val ring = (0 until n).map(i => (i, (i + 1) % n))
    val chords = Seq.fill(6 * n)((random.nextInt(n), random.nextInt(n)))
    (ring ++ chords).filter(_ != _).distinct.map((f, t) => Triplet[Int, Double, EdgeType](f, t, Some(1 + random.nextDouble()), Directed))

  private def named(ts: Seq[Triplet[Int, Double, EdgeType]]): Seq[Triplet[String, Double, EdgeType]] =
    ts.map(t => Triplet[String, Double, EdgeType](s"v${t.from}", s"v${t.to}", t.maybeAttribute, t.edgeType))

  private def directed[V](ts: Seq[Triplet[V, Double, EdgeType]]): DirectedGraph[V, Double] =
    DirectedGraph.triplesToTryGraph[V, Double](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[V, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  private def undirected(ts: Seq[Triplet[Int, Double, EdgeType]]): UndirectedGraph[Int, Double] =
    UndirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: UndirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  private given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering
