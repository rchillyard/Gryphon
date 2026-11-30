/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * `getConnexions` on the traversal engine — issue #53.
 *
 * ==What changed==
 *
 * It ran a hand-rolled DFS until 1.16.0, because the engine could not express it: the method needs
 * the incoming '''edge''', and Visitor has no notion of an edge. That is still true. What changed
 * is that the edge bookkeeping now sits '''beside''' the engine, which is what Dijkstra and Prim
 * have always done with their `pred` map and what #53 did not list among its options.
 *
 * ==The assertion that matters==
 *
 * #53 rejected looking the edge up by its endpoints, because `fromTriplets` builds parallel edges
 * (#184) and "the lookup can return the wrong edge, silently". That objection is sound against a
 * lookup that re-reads the graph. It does not apply to one that reads the very adjacency list the
 * engine walked — which is why the list is materialised once per vertex and shared. The parallel
 * cases below are here to hold that down: an off-by-one in the sharing would still produce a
 * plausible-looking tree, and only a graph with parallel edges could tell.
 */
class GetConnexionsSpec extends AnyFlatSpec with Matchers:

  private def directed(ts: Seq[Triplet[Int, Double, EdgeType]]): DirectedGraph[Int, Double] =
    DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: DirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  private def undirected(ts: Seq[Triplet[Int, Double, EdgeType]]): UndirectedGraph[Int, Double] =
    UndirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: UndirectedGraph[Int, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  /** Two parallel 0 -> 1 arcs with different weights, which `fromTriplets` builds happily (#184). */
  private def parallelArcs: DirectedGraph[Int, Double] = directed(Seq(
    Triplet(0, 1, Some(1.0), Directed),
    Triplet(0, 1, Some(99.0), Directed),
    Triplet(1, 2, Some(1.0), Directed)))

  /** A diamond: 2 and 3 are each reachable two ways, so the tree genuinely varies with the seed. */
  private def diamond: UndirectedGraph[Int, Double] = undirected(Seq(
    Triplet(0, 1, Some(1.0), Undirected),
    Triplet(0, 2, Some(1.0), Undirected),
    Triplet(1, 3, Some(1.0), Undirected),
    Triplet(2, 3, Some(1.0), Undirected)))

  behavior of "getConnexions"

  it should "record, for each vertex, an edge that ends at that vertex" in {
    given Random = Random(0)
    diamond.getConnexions[Double](0).connexions.foreach((v, e) => e.black shouldBe v)
  }

  it should "omit the start vertex, which is the root" in {
    given Random = Random(0)
    diamond.getConnexions[Double](0).connexions.keySet should not contain 0
  }

  it should "reach every vertex reachable from the start, and no others" in {
    given Random = Random(0)
    // A second component the start cannot reach.
    val g = undirected(Seq(
      Triplet(0, 1, Some(1.0), Undirected),
      Triplet(7, 8, Some(1.0), Undirected)))
    g.getConnexions[Double](0).connexions.keySet shouldBe Set(1)
  }

  it should "be a tree: every recorded parent is itself the start or recorded" in {
    given Random = Random(0)
    val c = diamond.getConnexions[Double](0)
    c.connexions.foreach { (_, e) =>
      withClue(s"parent ${e.white} of ${e.black} is neither the start nor reached: ") {
        (e.white == 0 || c.connexions.contains(e.white)) shouldBe true
      }
    }
  }

  it should "repeat itself for one seed" in {
    val g = diamond
    val a = g.getConnexions[Double](0)(using Random(7)).connexions
    val b = g.getConnexions[Double](0)(using Random(7)).connexions
    a shouldBe b
  }

  // Paired with the one above, as the reproducibility tests elsewhere in this suite are: a fixture
  // incapable of varying would let "repeats itself" pass while testing nothing (#184).
  it should "vary across seeds, the diamond being capable of varying" in {
    val g = diamond
    val distinct = (0 until 50).map(s => g.getConnexions[Double](0)(using Random(s)).connexions).toSet
    distinct.size should be > 1
  }

  behavior of "getConnexions with parallel edges"

  it should "record an edge that really is in the graph" in {
    val g = parallelArcs
    val present = g.edges.toSet
    (0 until 50).foreach { s =>
      g.getConnexions[Double](0)(using Random(s)).connexions.foreach { (v, e) =>
        withClue(s"seed $s recorded $e for $v, which is not an edge of the graph: ") {
          present.exists(p => p.white == e.white && p.black == e.black && p.attribute == e.attribute) shouldBe true
        }
      }
    }
  }

  it should "record one of the parallel edges for the vertex they both reach" in {
    val g = parallelArcs
    val recorded = (0 until 50).map(s => g.getConnexions[Double](0)(using Random(s)).connexions(1).attribute).toSet
    recorded should not be empty
    recorded.subsetOf(Set(1.0, 99.0)) shouldBe true
  }

  it should "still reach the whole graph when parallel edges are present" in {
    given Random = Random(0)
    parallelArcs.getConnexions[Double](0).connexions.keySet shouldBe Set(1, 2)
  }
