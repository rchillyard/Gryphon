/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import com.phasmidsoftware.gryphon.traverse.{MST, ShortestPaths}
import com.phasmidsoftware.visitor.core.DenseNodeIdentity
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * [[DenseVertices]] decides whether a weighted traversal may use Visitor's dense node identity,
 * whose queue index and visited set are arrays (#242). Two things matter: that the rule never
 * says yes for vertices that would make the arrays huge, and that choosing the dense path changes
 * nothing a caller can see. The second is checked by running each algorithm on a densely
 * numbered graph and on the same graph with its vertices renamed to be sparse, which takes the
 * hashed path, and comparing what comes back.
 */
class DenseVerticesSpec extends AnyFlatSpec with Matchers:

  behavior of "DenseVertices.qualifies"

  it should "accept non-negative Ints whose largest is under twice the count plus the slack" in {
    DenseVertices.qualifies(0 until 100) shouldBe true
    DenseVertices.qualifies(Seq(0)) shouldBe true
    DenseVertices.qualifies((0 until 10).map(_ * 2)) shouldBe true
    // Five vertices: the limit is 2 * 5 + 16 = 26, exclusive.
    DenseVertices.qualifies(Seq(0, 1, 2, 3, 25)) shouldBe true
    DenseVertices.qualifies(Seq(0, 1, 2, 3, 26)) shouldBe false
  }

  it should "refuse an empty graph, a negative vertex, a sparse numbering and non-Int vertices" in {
    DenseVertices.qualifies(Nil) shouldBe false
    DenseVertices.qualifies(Seq(0, 1, -1)) shouldBe false
    DenseVertices.qualifies(Seq(0, 1, 1_000_000_000)) shouldBe false
    DenseVertices.qualifies(Seq("a", "b")) shouldBe false
    DenseVertices.qualifies(Seq(0L, 1L)) shouldBe false
    DenseVertices.qualifies(Seq[Any](0, 1, "two")) shouldBe false
  }

  behavior of "DenseVertices.identityFor"

  it should "give the dense identity for a densely numbered graph, and the hashed one otherwise" in {
    DenseVertices.identityFor[Double, Int](directed(edges(Random(1)))) shouldBe a[DenseNodeIdentity[?]]
    DenseVertices.identityFor[Double, Int](directed(sparse(edges(Random(1))))) should not be a[DenseNodeIdentity[?]]
    val strings = directed(edges(Random(1)).map(t => Triplet(s"v${t.from}", s"v${t.to}", t.maybeAttribute, t.edgeType)))
    DenseVertices.identityFor[Double, String](strings) should not be a[DenseNodeIdentity[?]]
  }

  behavior of "a weighted traversal on a densely numbered graph"

  it should "find the same shortest paths with Dijkstra as on the sparse copy" in {
    for seed <- 0 until 5 do
      val ts = edges(Random(seed))
      val dense = seeded(seed)(ShortestPaths.dijkstra(directed(ts), 0))
      val hashed = seeded(seed)(ShortestPaths.dijkstra(directed(sparse(ts)), rename(0)))
      dense.keySet.map(rename) shouldBe hashed.keySet
      for v <- dense.keySet do
        TraversalResult.pathTo(dense)(v).map(rename) shouldBe TraversalResult.pathTo(hashed)(rename(v))
  }

  it should "find the same path with A* as on the sparse copy" in {
    for seed <- 0 until 5 do
      val ts = edges(Random(seed))
      val goal = n - 1
      val dense = seeded(seed)(ShortestPaths.aStar(directed(ts), 0, goal, (_: Int) => 0.0))
      val hashed = seeded(seed)(ShortestPaths.aStar(directed(sparse(ts)), rename(0), rename(goal), (_: Int) => 0.0))
      TraversalResult.pathTo(dense)(goal).map(rename) shouldBe TraversalResult.pathTo(hashed)(rename(goal))
  }

  it should "find the same minimum spanning tree with Prim as on the sparse copy" in {
    for seed <- 0 until 5 do
      val ts = edges(Random(seed)).map(t => t.copy[Int, Double, EdgeType](edgeType = Undirected))
      val dense = seeded(seed)(MST.prim(undirected(ts), 0))
      val hashed = seeded(seed)(MST.prim(undirected(sparse(ts)), rename(0)))
      dense.map.map((v, e) => rename(v) -> (Set(rename(e.black), rename(e.white)), e.attribute)) shouldBe
              hashed.map.map((v, e) => v -> (Set(e.black, e.white), e.attribute))
  }

  // -----------------------------------------------------------------------
  // Fixtures
  // -----------------------------------------------------------------------

  private val n = 200

  /** Run `f` with a generator of its own, seeded, as the traversals take one. */
  private def seeded[A](seed: Int)(f: Random ?=> A): A = f(using Random(seed))

  /**
   * A connected random graph on 0 … n-1: a ring, so everything is reachable, and random chords.
   * Weights are random doubles, so ties, which either path could break differently, do not occur.
   */
  private def edges(random: Random): Seq[Triplet[Int, Double, EdgeType]] =
    val ring = (0 until n).map(i => Triplet[Int, Double, EdgeType](i, (i + 1) % n, Some(1 + random.nextDouble()), Directed))
    val chords = Seq.fill(6 * n)(Triplet[Int, Double, EdgeType](random.nextInt(n), random.nextInt(n), Some(1 + random.nextDouble()), Directed))
    (ring ++ chords).filter(t => t.from != t.to)

  /** Spread the numbers far apart, so that the copy is not densely numbered. */
  private def rename(v: Int): Int = v * 1_000_003 + 7

  private def sparse(ts: Seq[Triplet[Int, Double, EdgeType]]): Seq[Triplet[Int, Double, EdgeType]] =
    ts.map(t => t.copy(from = rename(t.from), to = rename(t.to)))

  private def directed[V](ts: Seq[Triplet[V, Double, EdgeType]]): DirectedGraph[V, Double] =
    DirectedGraph.triplesToTryGraph[V, Double](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[V, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  private def undirected(ts: Seq[Triplet[Int, Double, EdgeType]]): UndirectedGraph[Int, Double] =
    UndirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: UndirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")
