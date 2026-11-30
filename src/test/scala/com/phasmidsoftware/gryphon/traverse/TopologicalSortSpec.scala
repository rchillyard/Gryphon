/*
 * Copyright (c) 2023. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.TraversalResult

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
            maybeTopologicalOrder.isRight shouldBe true
            val topologicalOrder = maybeTopologicalOrder.getOrElse(fail("expected a DAG"))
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
              case Right(TopologicalSort(map)) =>
                map.size shouldBe 7
                map(6) shouldBe 1
                map(3) shouldBe 0
                map(0) shouldBe 2
              case Left(cycle) =>
                fail(s"TopologicalSort.traversal failed: $cycle")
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
              case Right(_) =>
                fail("TopologicalSort.traversal succeeded when it shouldn't (acyclic graph?)")
              case Left(_) =>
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
            maybeOrder.isRight shouldBe true
            val order = maybeOrder.getOrElse(fail("expected a DAG"))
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
              case Right(TopologicalSort(map)) =>
                val edges = List(0 -> 5, 0 -> 2, 0 -> 1, 3 -> 6, 3 -> 5, 3 -> 4, 5 -> 2, 6 -> 4, 6 -> 0, 3 -> 2, 1 -> 4)
                edges.foreach { case (u, v) =>
                  withClue(s"Edge $u -> $v: rank($u)=${map(u)} should be < rank($v)=${map(v)}") {
                    map(u) should be < map(v)
                  }
                }
              case Left(cycle) =>
                fail(s"TopologicalSort.traversal failed: $cycle")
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
        maybeOrder.isRight shouldBe true
        val order = maybeOrder.getOrElse(fail("expected a DAG"))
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
        maybeOrder shouldBe Right(List(0, 1, 2, 3, 4))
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
        TopologicalSort.traversal(graph).isLeft shouldBe true
        // Since #193 the Left names the cycle rather than merely reporting that there was one.
        // Which vertex it starts from is an artefact of where the search entered, so this
        // compares up to rotation -- asserting a particular start would test the traversal
        // order and not the cycle.
        TopologicalSort.sort(graph) match {
          case Left(cycle) =>
            cycle.sameCycleAs(Cycle(Seq(0, 1))) shouldBe true
            cycle.toString should (be("0 -> 1 -> 0") or be("1 -> 0 -> 1"))
          case Right(order) =>
            fail(s"expected a cycle, got $order")
        }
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
        // The cycle is the self-loop at 1, of length one: the edge 0 -> 1 is not part of it.
        TopologicalSort.sort(graph) shouldBe Left(Cycle(Seq(1)))
        TopologicalSort.sort(graph).left.map(_.toString) shouldBe Left("1 -> 1")
        TopologicalSort.traversal(graph).isLeft shouldBe true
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
        TopologicalSort.sort(graph) shouldBe Left(Cycle(Seq(0)))
      case Failure(x) =>
        fail("graph construction failed", x)
    }
  }

  // -------------------------------------------------------------------------
  // findCycle (#193)
  // -------------------------------------------------------------------------
  // S&W's DirectedCycle, which docs/textbook-coverage.md recorded as missing. It is what fills
  // the Left of `sort`, and it is tested on its own because `sort` only ever exercises it on
  // graphs whose cycle `acyclic` has already found -- which is not the same coverage.

  behavior of "TopologicalSort.findCycle"

  /** Builds a directed graph from `Int -> Int` pairs, failing the test if construction does. */
  private def digraph(pairs: (Int, Int)*): DirectedGraph[Int, Unit] =
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] =
      pairs.map((a, b) => Triplet(a, b, None, Directed))
    triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match {
      case Success(g: DirectedGraph[Int, Unit] @unchecked) => g
      case other => fail(s"graph construction failed: $other")
    }

  it should "return None for a DAG" in {
    TopologicalSort.findCycle(digraph(0 -> 1, 1 -> 2, 0 -> 2, 2 -> 3)) shouldBe None
  }

  it should "find a three-vertex cycle" in {
    val cycle = TopologicalSort.findCycle(digraph(0 -> 1, 1 -> 2, 2 -> 0))
            .getOrElse(fail("expected a cycle"))
    cycle.sameCycleAs(Cycle(Seq(0, 1, 2))) shouldBe true
    cycle.length shouldBe 3
  }

  it should "find a self-loop, which is a cycle of length one" in {
    TopologicalSort.findCycle(digraph(5 -> 5)) shouldBe Some(Cycle(Seq(5)))
  }

  it should "report only the cycle, not the path leading into it" in {
    // 0 -> 1 -> 2 -> 3 -> 1: the tail 0 -> 1 is not part of the cycle, and a walk that simply
    // recorded everything visited would wrongly include it.
    val cycle = TopologicalSort.findCycle(digraph(0 -> 1, 1 -> 2, 2 -> 3, 3 -> 1))
            .getOrElse(fail("expected a cycle"))
    cycle.sameCycleAs(Cycle(Seq(1, 2, 3))) shouldBe true
    cycle.vertices should not contain 0
  }

  it should "find a cycle that lies in a later component" in {
    // 0 -> 1 is a component of its own and acyclic; the cycle is in the second component and is
    // unreachable from the first. A search rooted only at the first vertex would miss it, and
    // one that restarted with a fresh colour map per root would re-walk the whole graph.
    val cycle = TopologicalSort.findCycle(digraph(0 -> 1, 7 -> 8, 8 -> 9, 9 -> 7))
            .getOrElse(fail("expected a cycle"))
    cycle.sameCycleAs(Cycle(Seq(7, 8, 9))) shouldBe true
  }

  it should "not mistake a diamond for a cycle" in {
    // Two paths reach 3, so 3 is met twice. Meeting a vertex again is only a cycle when that
    // vertex is still on the current path -- the grey/black distinction. A visited-set DFS with
    // no notion of grey would report a cycle here.
    TopologicalSort.findCycle(digraph(0 -> 1, 0 -> 2, 1 -> 3, 2 -> 3)) shouldBe None
  }

  it should "give the same cycle on every call, whatever the seed" in {
    // Unlike `sort`, this reads `graph.edges` rather than the shuffled adjacency iterator, so it
    // takes no Random and cannot vary. That is what lets DirectedGraph.cycle be a lazy val
    // without acquiring the problem #131 found in topologicalOrder.
    val g = digraph(0 -> 1, 1 -> 2, 2 -> 0, 2 -> 3, 3 -> 4, 4 -> 2)
    val first = TopologicalSort.findCycle(g)
    for _ <- 1 to 10 do TopologicalSort.findCycle(g) shouldBe first
  }

  it should "agree with isCyclic on both answers" in {
    val dag = digraph(0 -> 1, 1 -> 2)
    val cyclic = digraph(0 -> 1, 1 -> 0)
    TopologicalSort.findCycle(dag).isDefined shouldBe dag.isCyclic
    TopologicalSort.findCycle(cyclic).isDefined shouldBe cyclic.isCyclic
  }

  it should "name a cycle whose every edge the graph actually has" in {
    // The strongest property available without pinning a particular answer: whatever cycle comes
    // back must be a closed walk in the graph. A reconstruction that spliced parent links from
    // the wrong search would still produce a plausible list of vertices.
    val g = digraph(0 -> 1, 1 -> 2, 2 -> 3, 3 -> 1, 3 -> 4, 4 -> 0)
    val cycle = TopologicalSort.findCycle(g).getOrElse(fail("expected a cycle"))
    val edges = g.edges.map(e => e.white -> e.black).toSet
    cycle.closed.sliding(2).foreach {
      case Seq(u, v) => withClue(s"$cycle claims an edge $u -> $v: ") {
        edges should contain(u -> v)
      }
      case _ => fail("sliding(2) gave a short window")
    }
  }

}
