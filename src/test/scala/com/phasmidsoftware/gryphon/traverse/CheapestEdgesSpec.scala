package com.phasmidsoftware.gryphon.traverse

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class CheapestEdgesSpec extends AnyFlatSpec with Matchers:

  behavior of "CheapestEdges"

  // A stand-in for an edge: only its identity matters here.
  private case class Arc(name: String)

  private val alwaysOpen: (Int, String) => Boolean = (_, _) => true
  private val neverOpen: (Int, String) => Boolean = (_, _) => false

  private def table() = CheapestEdges[String, Int, Arc]("s", 0)

  it should "know the start vertex at zero cost, with no edge" in {
    val t = table()
    t.costOf("s") shouldBe Some(0)
    t.edgeTo("s") shouldBe None
  }

  it should "know nothing of a vertex not yet discovered" in {
    val t = table()
    t.costOf("x") shouldBe None
    t.edgeTo("x") shouldBe None
  }

  it should "record a first discovery whether or not the frontier says it is open" in {
    val t = table()
    t.relax("a", 5, Arc("sa"))(neverOpen)
    t.costOf("a") shouldBe Some(5)
    t.edgeTo("a") shouldBe Some(Arc("sa"))
  }

  it should "record an improvement on a vertex still on the frontier" in {
    val t = table()
    t.relax("a", 5, Arc("sa"))(alwaysOpen)
    t.relax("a", 3, Arc("ba"))(alwaysOpen)
    t.costOf("a") shouldBe Some(3)
    t.edgeTo("a") shouldBe Some(Arc("ba"))
  }

  it should "ignore an improvement on a vertex no longer on the frontier, as Prim requires" in {
    val t = table()
    t.relax("a", 5, Arc("sa"))(alwaysOpen)
    t.relax("a", 3, Arc("ba"))(neverOpen)
    t.costOf("a") shouldBe Some(5)
    t.edgeTo("a") shouldBe Some(Arc("sa"))
  }

  it should "ignore an equal or higher cost, keeping the first edge on a tie" in {
    val t = table()
    t.relax("a", 5, Arc("sa"))(alwaysOpen)
    t.relax("a", 5, Arc("ba"))(alwaysOpen)
    t.relax("a", 7, Arc("ca"))(alwaysOpen)
    t.costOf("a") shouldBe Some(5)
    t.edgeTo("a") shouldBe Some(Arc("sa"))
  }

  it should "ask the frontier about the known cost and the vertex, and only for an improvement" in {
    val t = table()
    var asked = List.empty[(Int, String)]
    val recording: (Int, String) => Boolean = (c, w) => { asked = (c, w) :: asked; true }
    t.relax("a", 5, Arc("sa"))(recording)
    t.relax("a", 6, Arc("ba"))(recording)
    t.relax("a", 4, Arc("ca"))(recording)
    asked shouldBe List((5, "a"))
  }

  it should "not give the start vertex an edge when offered one that is no cheaper" in {
    val t = table()
    t.relax("s", 2, Arc("as"))(alwaysOpen)
    t.costOf("s") shouldBe Some(0)
    t.edgeTo("s") shouldBe None
  }
