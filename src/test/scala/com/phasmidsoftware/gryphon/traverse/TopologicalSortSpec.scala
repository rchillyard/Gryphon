/*
 * Copyright (c) 2023. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse

import com.phasmidsoftware.gryphon.adjunct.DirectedGraph
import com.phasmidsoftware.gryphon.adjunct.DirectedGraph.triplesToTryGraph
import com.phasmidsoftware.gryphon.core.*
import com.phasmidsoftware.gryphon.parse.GraphParser
import com.phasmidsoftware.gryphon.util.TryUsing
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should
import scala.io.Source
import scala.util.*

class TopologicalSortSpec extends AnyFlatSpec with should.Matchers {

  behavior of "TopologicalSort"

  // --- Existing tests (kept as-is) ---

  it should "sort" in {
    val p: GraphParser[Int, Unit, EdgeType] = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("dag.graph"))
    val zsy: Try[Seq[Triplet[Int, Unit, EdgeType]]] = TryUsing.tryIt(triedSource) {
      (source: Source) => p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    }
    zsy match {
      case Success(triplets) =>
        triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
          case Success(graph: DirectedGraph[_, _]) =>
            graph.vertexMap.map.size shouldBe 7
            graph.edges.size shouldBe 11
            graph match {
              case g: EdgeTraversable[Int, Unit] @unchecked =>
                val traversal = TraversalResult.edgeTraversal[Int, Unit, String](edge => s"${edge.white} -> ${edge.black}")(g)
                traversal.keySet.size shouldBe 11
                traversal.edgeTraverse(3) shouldBe "3 -> 6"
                traversal.edgeTraverse(10) shouldBe "0 -> 5"
            }
            val maybeTopologicalOrder = TopologicalSort.sort(graph)
            maybeTopologicalOrder.isDefined shouldBe true
            val topologicalOrder = maybeTopologicalOrder.get
            val possibleOrders = List(
              List(3, 6, 0, 1, 4, 5, 2),
              List(3, 6, 0, 5, 2, 1, 4),
              List(3, 6, 0, 5, 1, 4, 2)
            )
            possibleOrders.contains(topologicalOrder) shouldBe true
          case Failure(x) =>
            fail("parse failed: ", x)
        }
      case Failure(x) =>
        fail("parse failed", x)
    }
  }

  it should "topological sort successfully" in {
    val p = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("dag.graph"))
    val zsy: Try[Seq[Triplet[Int, Unit, EdgeType]]] = TryUsing.tryIt(triedSource) {
      (source: Source) => p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    }
    zsy match {
      case Success(triplets) =>
        triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
          case Success(graph: DirectedGraph[_, _]) =>
            TopologicalSort.traversal(graph) match {
              case Some(TopologicalSort(map)) =>
                map.size shouldBe 7
                map(6) shouldBe 1
                map(3) shouldBe 0
                map(0) shouldBe 2
              case None =>
                fail("TopologicalSort.traversal failed (cyclic graph?)")
            }
          case Failure(x) =>
            fail("parse failed: ", x)
        }
      case Failure(x) =>
        fail("parse failed", x)
    }
  }

  it should "topological sort failing" in {
    val p = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("directed.graph"))
    val zsy: Try[Seq[Triplet[Int, Unit, EdgeType]]] = TryUsing.tryIt(triedSource) {
      (source: Source) => p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    }
    zsy match {
      case Success(triplets) =>
        triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
          case Success(graph: DirectedGraph[_, _]) =>
            TopologicalSort.traversal(graph) match {
              case Some(TopologicalSort(map)) =>
                fail("TopologicalSort.traversal succeeded when it shouldn't (acyclic graph?)")
              case None =>
                succeed
            }
          case Failure(x) =>
            fail("parse failed: ", x)
        }
      case Failure(x) =>
        fail("parse failed", x)
    }
  }

  // --- New tests ---

  it should "topological sort result satisfies edge ordering constraints" in {
    // For every edge u -> v in the DAG, u must appear before v in the sort order.
    // dag.graph edges: 0->5, 0->2, 0->1, 3->6, 3->5, 3->4, 5->2, 6->4, 6->0, 3->2, 1->4
    val p = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("dag.graph"))
    val zsy: Try[Seq[Triplet[Int, Unit, EdgeType]]] = TryUsing.tryIt(triedSource) {
      (source: Source) => p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    }
    zsy match {
      case Success(triplets) =>
        triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
          case Success(graph: DirectedGraph[_, _]) =>
            val maybeOrder = TopologicalSort.sort(graph)
            maybeOrder shouldBe defined
            val order = maybeOrder.get
            val pos = order.zipWithIndex.toMap
            // Check all edges: source must come before target in the ordering
            val edges = List(0 -> 5, 0 -> 2, 0 -> 1, 3 -> 6, 3 -> 5, 3 -> 4, 5 -> 2, 6 -> 4, 6 -> 0, 3 -> 2, 1 -> 4)
            edges.foreach { case (u, v) =>
              withClue(s"Edge $u -> $v violated: $u at pos ${pos(u)}, $v at pos ${pos(v)}") {
                pos(u) should be < pos(v)
              }
            }
          case Failure(x) =>
            fail("parse failed: ", x)
        }
      case Failure(x) =>
        fail("parse failed", x)
    }
  }

  it should "traversal rank ordering: earlier in topological order means lower rank" in {
    // TopologicalSort.traversal returns a map of vertex -> rank.
    // For every edge u->v in the DAG, rank(u) < rank(v).
    val p = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("dag.graph"))
    val zsy: Try[Seq[Triplet[Int, Unit, EdgeType]]] = TryUsing.tryIt(triedSource) {
      (source: Source) => p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    }
    zsy match {
      case Success(triplets) =>
        triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
          case Success(graph: DirectedGraph[_, _]) =>
            TopologicalSort.traversal(graph) match {
              case Some(TopologicalSort(map)) =>
                val edges = List(0 -> 5, 0 -> 2, 0 -> 1, 3 -> 6, 3 -> 5, 3 -> 4, 5 -> 2, 6 -> 4, 6 -> 0, 3 -> 2, 1 -> 4)
                edges.foreach { case (u, v) =>
                  withClue(s"Edge $u -> $v: rank($u)=${map(u)} should be < rank($v)=${map(v)}") {
                    map(u) should be < map(v)
                  }
                }
              case None =>
                fail("TopologicalSort.traversal failed")
            }
          case Failure(x) =>
            fail("parse failed: ", x)
        }
      case Failure(x) =>
        fail("parse failed", x)
    }
  }

  it should "topological sort on a two-vertex graph with one edge" in {
    // Simple: 10 -> 20
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] =
      Seq(Triplet(10, 20, None, Directed))
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[_, _]) =>
        val maybeOrder = TopologicalSort.sort(graph)
        maybeOrder shouldBe defined
        val order = maybeOrder.get
        order.indexOf(10) should be < order.indexOf(20)
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  it should "topological sort on a linear chain respects full ordering" in {
    // 0 -> 1 -> 2 -> 3 -> 4
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(1, 2, None, Directed),
      Triplet(2, 3, None, Directed),
      Triplet(3, 4, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[_, _]) =>
        val maybeOrder = TopologicalSort.sort(graph)
        maybeOrder shouldBe defined
        maybeOrder.get shouldBe List(0, 1, 2, 3, 4)
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  it should "detect cycle in two-vertex cyclic graph" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(1, 0, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[_, _]) =>
        TopologicalSort.traversal(graph) shouldBe None
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  // A self-loop is a cycle of length one. Gryphon does not intend to admit one at all
  // (issue #86), but until the graph types forbid it, `sort` must not hand back an order
  // for a graph that has none. See issue #78: `acyclic` used `<=`, which a self-loop
  // satisfies trivially, so this returned Some(List(0, 1)).

  it should "detect a self-loop as a cycle" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(1, 1, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[_, _]) =>
        TopologicalSort.sort(graph) shouldBe None
        TopologicalSort.traversal(graph) shouldBe None
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  it should "detect a lone self-loop as a cycle" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 0, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[_, _]) =>
        TopologicalSort.sort(graph) shouldBe None
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  // --- sortOrThrow (#188) ---

  // The point of the method is the call site. `ShortestPaths.acyclic` throws on a cyclic graph in
  // any case, so routing its order through `Option.get` moved the same failure one line earlier
  // and reported it as "None.get". The order is unchanged; only the failure improves.

  it should "sortOrThrow give the same order as sort, for a DAG" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(1, 2, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[Int, Unit] @unchecked) =>
        TopologicalSort.sortOrThrow(graph) shouldBe Seq(0, 1, 2)
        TopologicalSort.sortOrThrow(graph) shouldBe TopologicalSort.sort(graph).get
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  it should "sortOrThrow throw IllegalArgumentException, saying so, for a cyclic graph" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(1, 0, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[Int, Unit] @unchecked) =>
        // The type matters as much as the message: AcyclicShortestPaths throws the same one for a
        // cyclic graph, so a caller sees a single exception type whichever route the order took.
        val thrown = the[IllegalArgumentException] thrownBy TopologicalSort.sortOrThrow(graph)
        thrown.getMessage should include("contains a cycle")
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  it should "sortOrThrow throw for a self-loop" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(Triplet(0, 0, None, Directed))
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[Int, Unit] @unchecked) =>
        val thrown = the[IllegalArgumentException] thrownBy TopologicalSort.sortOrThrow(graph)
        thrown.getMessage should include("contains a cycle")
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  // The generator has to reach it, or the method is useless in the one call it exists for --
  // `acyclic`'s order-taking overload, whose whole purpose is reproducibility. The fixture is a
  // source with four leaves rather than a diamond: #131's first attempt used a four-vertex
  // diamond and passed with the threading reverted, because the DFS left nothing to shuffle.
  it should "sortOrThrow thread a seeded Random, and vary without one" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(0, 1, None, Directed),
      Triplet(0, 2, None, Directed),
      Triplet(0, 3, None, Directed),
      Triplet(0, 4, None, Directed)
    )
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(graph: DirectedGraph[Int, Unit] @unchecked) =>
        def ordered(seed: Int): Seq[Int] = TopologicalSort.sortOrThrow(graph)(using Random(seed))

        (0 until 10).foreach(s => ordered(s) shouldBe ordered(s))
        // Non-vacuity: a seed that decided nothing would satisfy the line above just as well.
        (0 until 40).map(ordered).distinct.size should be > 1
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }
}
