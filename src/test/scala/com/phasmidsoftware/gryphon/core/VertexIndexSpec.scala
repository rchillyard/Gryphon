/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * [[VertexIndex]] numbers a graph's vertices and lays out its adjacencies in compressed form
 * (#235). What matters is that nothing is lost or changed by the layout: every vertex has a number
 * and comes back from it, and each vertex's adjacencies, walked through the index, are exactly
 * the vertex's own, each with the number of the vertex it leads to.
 */
class VertexIndexSpec extends AnyFlatSpec with Matchers:

  given Ordering[Double] = scala.math.Ordering.Double.TotalOrdering
  given Random = Random(42)

  private val triplets: Seq[Triplet[String, Double, EdgeType]] = Seq(
    Triplet("a", "b", Some(1.0), Directed),
    Triplet("a", "c", Some(2.0), Directed),
    Triplet("b", "c", Some(3.0), Directed),
    Triplet("c", "a", Some(4.0), Directed),
    Triplet("d", "a", Some(5.0), Directed))

  private def directed: DirectedGraph[String, Double] =
    DirectedGraph.triplesToTryGraph[String, Double](Vertex.createWithSet)(triplets) match
      case Success(g: DirectedGraph[String, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")

  behavior of "VertexIndex"

  it should "number every vertex 0 until size, and give each back from its number" in {
    val index = directed.vertexMap.index
    index.size shouldBe 4
    val numbers = Seq("a", "b", "c", "d").map(v => index.numberOf(v).getOrElse(fail(s"$v has no number")))
    numbers.sorted shouldBe (0 until 4)
    for v <- Seq("a", "b", "c", "d") do index.vertex(index.numberOf(v).get) shouldBe v
  }

  it should "have no number for a vertex not in the graph" in {
    directed.vertexMap.index.numberOf("z") shouldBe None
  }

  it should "give each vertex exactly its own adjacencies, with their far ends numbered" in {
    val g = directed
    val index = g.vertexMap.index
    for v <- Seq("a", "b", "c", "d") do
      val walked = index.adjacencies(index.numberOf(v).get).toSeq
      walked.map(_._2).toSet shouldBe g.vertexMap.map(v).adjacencies.iterator.toSet
      for (w, adjacency) <- walked do index.vertex(w) shouldBe adjacency.vertex
  }

  it should "give a vertex with no outgoing edges no adjacencies" in {
    val sinkOnly = DirectedGraph.triplesToTryGraph[String, Double](Vertex.createWithSet)(Seq(Triplet("p", "q", Some(1.0), Directed))) match
      case Success(g: DirectedGraph[String, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")
    val i2 = sinkOnly.vertexMap.index
    i2.adjacencies(i2.numberOf("q").get) shouldBe empty
  }

  it should "number an undirected edge's far end from each of its ends" in {
    val g = UndirectedGraph.triplesToTryGraph[String, Double](Vertex.createWithSet)(Seq(Triplet("x", "y", Some(1.0), Undirected))) match
      case Success(g: UndirectedGraph[String, Double] @unchecked) => g
      case other => fail(s"construction failed: $other")
    val index = g.vertexMap.index
    val x = index.numberOf("x").get
    val y = index.numberOf("y").get
    index.adjacencies(x).map(_._1).toSeq shouldBe Seq(y)
    index.adjacencies(y).map(_._1).toSeq shouldBe Seq(x)
  }

  it should "be built once per vertex map" in {
    val m = directed.vertexMap
    m.index shouldBe theSameInstanceAs(m.index)
  }
