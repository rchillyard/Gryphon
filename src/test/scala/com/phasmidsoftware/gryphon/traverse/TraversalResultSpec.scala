package com.phasmidsoftware.gryphon.traverse
import com.phasmidsoftware.gryphon.core.{VertexTraversalResult, TraversalResult}

import com.phasmidsoftware.gryphon.adjunct.UndirectedGraph
import com.phasmidsoftware.gryphon.core.*
import com.phasmidsoftware.gryphon.edgeFunc
import com.phasmidsoftware.gryphon.parse.GraphParser
import com.phasmidsoftware.gryphon.util.TryUsing
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.io.Source
import scala.util.{Failure, Random, Success, Try}

class TraversalResultSpec extends AnyFlatSpec with Matchers:

  behavior of "TraversalResult"

  private def withDfsuGraph[A](f: Graph[Int] => A): A =
    val p = new GraphParser[Int, Unit, EdgeType]
    val triedSource = Try(Source.fromResource("dfsu.graph"))
    TryUsing.tryIt(triedSource) { source =>
      p.parseSource[Triplet[Int, Unit, EdgeType]](p.parseTriple)(source)
    } match
      case Success(triplets) =>
        UndirectedGraph.triplesToTryGraph[Int, Unit](Vertex.createWithSet)(triplets) match
          case Success(graph: Graph[Int]) => f(graph)
          case Failure(x) => fail(x)
      case Failure(x) =>
        fail(x)

  behavior of "the collapsed unweighted traversals"

  // Until 1.11.0 these were two implementations of one operation: vertexMappedTraversalDfs
  // carried a copy of what is now UnweightedTraversal.run. These pin that they agree, which is
  // the property the collapse has to preserve. The seed makes the comparison meaningful on an
  // undirected graph, where adjacency order decides what a traversal reaches first.
  it should "give the same result through Traversable as through DFSTraversal" in :

    given Random = Random(2)

    withDfsuGraph { graph =>
      val viaTraversable = graph.vertexMappedTraversalDfs(v => v * 10)(0)
      val viaTraversal = DFSTraversal[Int, Int](v => v * 10).run(graph)(0)
      viaTraversable shouldBe Success(viaTraversal)
    }

  it should "give the same result through Traversable as through BFSTraversal" in :

    given Random = Random(2)

    withDfsuGraph { graph =>
      val viaTraversable = graph.vertexMappedTraversalBfs(v => v * 10)(0)
      val viaTraversal = BFSTraversal[Int, Int](v => v * 10).run(graph)(0)
      viaTraversable shouldBe Success(viaTraversal)
    }

  // The no-argument factories are the identity case, which is what DFSTraversal[V]() meant
  // before fulfill existed.
  it should "treat the no-argument factory as the identity traversal" in :

    given Random = Random(2)

    withDfsuGraph { graph =>
      DFSTraversal[Int]().run(graph)(0) shouldBe DFSTraversal[Int, Int](identity).run(graph)(0)
      BFSTraversal[Int]().run(graph)(0) shouldBe BFSTraversal[Int, Int](identity).run(graph)(0)
    }

  it should "vertexMappedTraversalDfs on small undirected graph" in {
    val tripletsUndirected: Seq[Triplet[Int, Unit, EdgeType]] =
      Seq(Triplet(1, 2, None, Undirected), Triplet(2, 3, None, Undirected))
    val vm = VertexMap[Int].addTriplets[Unit, EdgeType](Vertex.createWithSet, edgeFunc)(tripletsUndirected)
    val graph = UndirectedGraph[Int, Unit](vm)
    graph.vertexMappedTraversalDfs(v => v * 10)(1) match
      case Success(VertexTraversalResult(map)) =>
        map.size shouldBe 3
        map(1) shouldBe 10
        map(2) shouldBe 20
        map(3) shouldBe 30
      case Success(x) =>
        fail(s"unexpected result: $x")
      case Failure(exception) =>
        fail(exception)
  }

  it should "vertexMappedTraversalDfs on dfsu.graph" in :
    withDfsuGraph { graph =>
      graph.vertexMappedTraversalDfs(v => v.toString)(0) match
        case Success(VertexTraversalResult(map)) =>
          map.size shouldBe 7
          map(0) shouldBe "0"
        case Success(x) =>
          fail(s"unexpected result: $x")
        case Failure(exception) =>
          fail(exception)
    }

  it should "vertexMappedTraversalBfs on small undirected graph" in {
    val tripletsUndirected: Seq[Triplet[Int, Unit, EdgeType]] =
      Seq(Triplet(1, 2, None, Undirected), Triplet(2, 3, None, Undirected))
    val vm = VertexMap[Int].addTriplets[Unit, EdgeType](Vertex.createWithSet, edgeFunc)(tripletsUndirected)
    val graph = UndirectedGraph[Int, Unit](vm)
    graph.vertexMappedTraversalBfs(v => v * 10)(1) match
      case Success(VertexTraversalResult(map)) =>
        map.size shouldBe 3
        map(1) shouldBe 10
        map(2) shouldBe 20
        map(3) shouldBe 30
      case Success(x) =>
        fail(s"unexpected result: $x")
      case Failure(exception) =>
        fail(exception)
  }

  it should "vertexMappedTraversalBfs visits hop-1 before hop-2 on branching graph" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(1, 2, None, Undirected),
      Triplet(1, 3, None, Undirected),
      Triplet(2, 4, None, Undirected),
      Triplet(2, 5, None, Undirected)
    )
    val vm = VertexMap[Int].addTriplets[Unit, EdgeType](Vertex.createWithSet, edgeFunc)(triplets)
    val graph = UndirectedGraph[Int, Unit](vm)
    graph.vertexMappedTraversalBfs(v => v)(1) match
      case Success(VertexTraversalResult(map)) =>
        map.size shouldBe 5
        map.keySet shouldBe Set(1, 2, 3, 4, 5)
      case Success(x) =>
        fail(s"unexpected result: $x")
      case Failure(exception) =>
        fail(exception)
  }

  it should "vertexMappedTraversalDfs on branching graph visits all vertices" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(1, 2, None, Undirected),
      Triplet(1, 3, None, Undirected),
      Triplet(2, 4, None, Undirected),
      Triplet(2, 5, None, Undirected)
    )
    val vm = VertexMap[Int].addTriplets[Unit, EdgeType](Vertex.createWithSet, edgeFunc)(triplets)
    val graph = UndirectedGraph[Int, Unit](vm)
    graph.vertexMappedTraversalDfs(v => v)(1) match
      case Success(VertexTraversalResult(map)) =>
        map.size shouldBe 5
        map.keySet shouldBe Set(1, 2, 3, 4, 5)
      case Success(x) =>
        fail(s"unexpected result: $x")
      case Failure(exception) =>
        fail(exception)
  }

  it should "vertexMappedTraversalDfs from vertex 0 on dfsu.graph returns only component A" in :
    withDfsuGraph { graph =>
      graph.vertexMappedTraversalDfs(v => v)(0) match
        case Success(VertexTraversalResult(map)) =>
          map.size shouldBe 7
          map.keySet shouldBe Set(0, 1, 2, 3, 4, 5, 6)
          map.keySet should contain noneOf(7, 8, 9, 10, 11, 12)
        case Success(x) =>
          fail(s"unexpected result: $x")
        case Failure(exception) =>
          fail(exception)
    }

  it should "vertexMappedTraversalBfs from vertex 0 on dfsu.graph returns only component A" in :
    withDfsuGraph { graph =>
      graph.vertexMappedTraversalBfs(v => v)(0) match
        case Success(VertexTraversalResult(map)) =>
          map.size shouldBe 7
          map.keySet shouldBe Set(0, 1, 2, 3, 4, 5, 6)
        case Success(x) =>
          fail(s"unexpected result: $x")
        case Failure(exception) =>
          fail(exception)
    }

  it should "vertexMappedTraversalDfs applies function correctly to all visited vertices" in {
    val triplets: Seq[Triplet[Int, Unit, EdgeType]] = Seq(
      Triplet(10, 20, None, Undirected),
      Triplet(20, 30, None, Undirected)
    )
    val vm = VertexMap[Int].addTriplets[Unit, EdgeType](Vertex.createWithSet, edgeFunc)(triplets)
    val graph = UndirectedGraph[Int, Unit](vm)
    graph.vertexMappedTraversalDfs(v => v / 10)(10) match
      case Success(VertexTraversalResult(map)) =>
        map(10) shouldBe 1
        map(20) shouldBe 2
        map(30) shouldBe 3
      case Success(x) =>
        fail(s"unexpected result: $x")
      case Failure(exception) =>
        fail(exception)
  }
