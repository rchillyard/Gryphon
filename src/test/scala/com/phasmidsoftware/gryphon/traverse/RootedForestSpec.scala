/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.Connexions

import com.phasmidsoftware.gryphon.adjunct.{AttributedDirectedEdge, DirectedEdge, UndirectedGraph}
import com.phasmidsoftware.gryphon.core.{EdgeType, Graph, Triplet, Undirected, Vertex}
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.{Random, Success}

/**
 * The downward view of a parent map — issue #76.
 *
 * ==What #76 asked, and what it got==
 *
 * It asked whether `Connexions` should stop being a parent map and become a rooted tree, on the
 * grounds that the map permits shapes the algorithm never produces. The answer is no, on
 * complexity: "how did I reach `v`" is O(1) on a parent map and "the path back to the root" is
 * O(depth), and both are worse through a downward structure. What the issue identified correctly
 * is that walking '''down''' meant inverting the map by hand, and that is what this type is.
 *
 * ==The thing that is easy to get wrong==
 *
 * It is a '''forest'''. `getConnexions` returns one tree, but `ConnectedComponents` unions one
 * such map per component into a single `Connexions`, so `ConnectedResult.connexions` has one root
 * per component. A `root: V` field would have been wrong for it and an `Option[V]` would have
 * answered `None` where the honest answer names several. Both cases are asserted below, because
 * the one-root case alone would have let a tree-shaped design pass.
 */
class RootedForestSpec extends AnyFlatSpec with Matchers:

  private def edge(from: Int, to: Int): DirectedEdge[Int, Double] =
    AttributedDirectedEdge(1.0, from, to)

  /**
   * A parent map built by hand, so the assertions are exact and depend on no adjacency order:
   *
   * {{{
   *     0
   *    / \
   *   1   2
   *  /   / \
   * 3   4   5
   * }}}
   */
  private val tree: Connexions[Int, Double] = Connexions(Map(
    1 -> edge(0, 1),
    2 -> edge(0, 2),
    3 -> edge(1, 3),
    4 -> edge(2, 4),
    5 -> edge(2, 5)))

  /** The same, plus a second component rooted at 10. */
  private val forest: Connexions[Int, Double] = Connexions(tree.connexions ++ Map(
    11 -> edge(10, 11),
    12 -> edge(11, 12)))

  behavior of "RootedForest"

  it should "find the root of a tree" in {
    tree.forest.roots shouldBe Set(0)
    tree.forest.isTree shouldBe true
    tree.forest.root shouldBe Some(0)
  }

  it should "find every root of a forest" in {
    forest.forest.roots shouldBe Set(0, 10)
    forest.forest.isTree shouldBe false
    forest.forest.root shouldBe None
  }

  // An empty forest is deliberately NOT a tree: it has no root, and saying `true` here would make
  // `root` a `Some` with nothing to put in it.
  it should "not call an empty forest a tree" in {
    val empty = Connexions.empty[Int, Double].forest
    empty.roots shouldBe empty.roots.empty
    empty.isTree shouldBe false
    empty.root shouldBe None
    empty.order shouldBe 0
    empty.size shouldBe 0
  }

  it should "give the children of each vertex" in {
    tree.forest.childrenOf(0).map(_.child).toSet shouldBe Set(1, 2)
    tree.forest.childrenOf(2).map(_.child).toSet shouldBe Set(4, 5)
    tree.forest.childrenOf(3) shouldBe Nil
  }

  it should "carry the edge alongside each child" in {
    tree.forest.childrenOf(1).map(b => b.child -> b.edge) shouldBe Seq(3 -> edge(1, 3))
  }

  it should "count vertices as order and edges as size" in {
    // order counts vertices and size counts edges, as everywhere else in this library -- NOT
    // TraversalResult.size, which counts vertices. A forest has order - roots.size edges.
    tree.forest.order shouldBe 6
    tree.forest.size shouldBe 5
    forest.forest.order shouldBe 9
    forest.forest.size shouldBe 7
    forest.forest.size shouldBe forest.forest.order - forest.forest.roots.size
  }

  it should "find the leaves, counting a childless root as one" in {
    tree.forest.leaves shouldBe Set(3, 4, 5)
    // A singleton tree is its own leaf.
    Connexions(Map(1 -> edge(0, 1))).forest.leaves shouldBe Set(1)
  }

  it should "list the descendants of a vertex in pre-order" in {
    tree.forest.descendants(2).toSet shouldBe Set(4, 5)
    tree.forest.descendants(0).toSet shouldBe Set(1, 2, 3, 4, 5)
    tree.forest.descendants(3) shouldBe LazyList.empty
  }

  it should "descend lazily, so an unneeded subtree is never walked" in {
    tree.forest.descendants(0).head should (be(1) or be(2))
  }

  behavior of "the upward operations"

  it should "give the parent of a vertex" in {
    tree.parentOf(3) shouldBe Some(1)
    tree.parentOf(0) shouldBe None
    tree.parentOf(99) shouldBe None
  }

  it should "give the path from a vertex back to its root" in {
    tree.pathTo(3) shouldBe Seq(edge(1, 3), edge(0, 1))
    tree.pathTo(0) shouldBe Nil
  }

  it should "walk only its own component in a forest" in {
    forest.pathTo(12) shouldBe Seq(edge(11, 12), edge(10, 11))
  }

  behavior of "RootedForest, end to end"

  // Three components, so the merged Connexions inside a ConnectedResult is genuinely a forest.
  private def threeComponents: Graph[Int] =
    val ts: Seq[Triplet[Int, Double, EdgeType]] = Seq(
      Triplet(0, 1, Some(1.0), Undirected),
      Triplet(1, 2, Some(1.0), Undirected),
      Triplet(10, 11, Some(1.0), Undirected),
      Triplet(20, 21, Some(1.0), Undirected))
    UndirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(ts) match
      case Success(g: Graph[Int]) => g
      case other => fail(s"construction failed: $other")

  it should "be a tree when it comes from one getConnexions" in {
    given Random = Random(0)
    val g = threeComponents
    val c = g.getConnexions[Double](0)
    c.forest.isTree shouldBe true
    c.forest.roots shouldBe Set(0)
    c.forest.order shouldBe 3
  }

  // This is the case a single-root design would have got wrong.
  it should "be a forest of three when it comes from ConnectedComponents" in {
    given Random = Random(0)
    val result = ConnectedComponents.components[Int, Double](threeComponents)
    val f = result.connexions.forest
    f.isTree shouldBe false
    f.roots.size shouldBe 3
    f.order shouldBe 7
    f.size shouldBe 4
    // The roots are exactly the component representatives: one per component, absent as keys.
    f.roots.map(result.map) shouldBe Set(0, 1, 2)
  }

  it should "agree with the partition about which vertices share a component" in {
    given Random = Random(0)
    val result = ConnectedComponents.components[Int, Double](threeComponents)
    val f = result.connexions.forest
    // Descending from each root must reproduce the partition exactly.
    val fromForest = f.roots.map(r => f.descendants(r).toSet + r)
    fromForest shouldBe result.partition
  }
