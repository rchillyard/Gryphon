package com.phasmidsoftware.gryphon.traverse

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

/**
 * [[CheapestEdges]] has two backings (#235), a hash map keyed by node and arrays indexed by node
 * number, and they must make the same decisions. So every behaviour below is run against both:
 * the hashed table with nodes named by strings, and the indexed one with the same nodes numbered.
 */
class CheapestEdgesSpec extends AnyFlatSpec with Matchers:

  // A stand-in for an edge: only its identity matters here.
  private case class Arc(name: String)

  private val names = Seq("s", "a", "x")

  behavior of "CheapestEdges.hashed"
  behaves[String](() => CheapestEdges.hashed[String, Int, Arc]("s", 0), identity)

  behavior of "CheapestEdges.indexed"
  behaves[Int](() => CheapestEdges.indexed[Int, Arc](names.size, 0, 0), names.indexOf)

  /**
   * The behaviours, for a table whose start node is the one named "s".
   *
   * @param table makes an empty table.
   * @param node  the node with a given name.
   */
  private def behaves[N](table: () => CheapestEdges[N, Int, Arc], node: String => N): Unit =
    val s = node("s")
    val a = node("a")
    val x = node("x")
    val alwaysOpen: (Int, N) => Boolean = (_, _) => true
    val neverOpen: (Int, N) => Boolean = (_, _) => false

    it should "know the start node at zero cost, with no edge" in {
      val t = table()
      t.costOf(s) shouldBe Some(0)
      t.edgeTo(s) shouldBe None
    }

    it should "know nothing of a node not yet discovered" in {
      val t = table()
      t.costOf(x) shouldBe None
      t.edgeTo(x) shouldBe None
    }

    it should "record a first discovery whether or not the frontier says it is open" in {
      val t = table()
      t.relax(a, 5, Arc("sa"))(neverOpen)
      t.costOf(a) shouldBe Some(5)
      t.edgeTo(a) shouldBe Some(Arc("sa"))
    }

    it should "record an improvement on a node still on the frontier" in {
      val t = table()
      t.relax(a, 5, Arc("sa"))(alwaysOpen)
      t.relax(a, 3, Arc("ba"))(alwaysOpen)
      t.costOf(a) shouldBe Some(3)
      t.edgeTo(a) shouldBe Some(Arc("ba"))
    }

    it should "ignore an improvement on a node no longer on the frontier, as Prim requires" in {
      val t = table()
      t.relax(a, 5, Arc("sa"))(alwaysOpen)
      t.relax(a, 3, Arc("ba"))(neverOpen)
      t.costOf(a) shouldBe Some(5)
      t.edgeTo(a) shouldBe Some(Arc("sa"))
    }

    it should "ignore an equal or higher cost, keeping the first edge on a tie" in {
      val t = table()
      t.relax(a, 5, Arc("sa"))(alwaysOpen)
      t.relax(a, 5, Arc("ba"))(alwaysOpen)
      t.relax(a, 7, Arc("ca"))(alwaysOpen)
      t.costOf(a) shouldBe Some(5)
      t.edgeTo(a) shouldBe Some(Arc("sa"))
    }

    it should "ask the frontier about the known cost and the node, and only for an improvement" in {
      val t = table()
      var asked = List.empty[(Int, N)]
      val recording: (Int, N) => Boolean = (c, w) => { asked = (c, w) :: asked; true }
      t.relax(a, 5, Arc("sa"))(recording)
      t.relax(a, 6, Arc("ba"))(recording)
      t.relax(a, 4, Arc("ca"))(recording)
      asked shouldBe List((5, a))
    }

    it should "not give the start node an edge when offered one that is no cheaper" in {
      val t = table()
      t.relax(s, 2, Arc("as"))(alwaysOpen)
      t.costOf(s) shouldBe Some(0)
      t.edgeTo(s) shouldBe None
    }
