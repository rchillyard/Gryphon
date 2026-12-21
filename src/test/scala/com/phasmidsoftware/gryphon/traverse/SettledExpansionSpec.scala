package com.phasmidsoftware.gryphon.traverse

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

class SettledExpansionSpec extends AnyFlatSpec with Matchers:

  behavior of "SettledExpansion"

  // An expansion that counts how often it is computed: (cost, vertex) => its two neighbours.
  private def counting(): (SettledExpansion[(Int, String), (Int, String)], () => Int) =
    var calls = 0
    val expansion = SettledExpansion[(Int, String), (Int, String)] { (n: (Int, String)) =>
      calls += 1
      List((n._1 + 1, n._2 + "a"), (n._1 + 2, n._2 + "b"))
    }
    (expansion, () => calls)

  it should "expand once when reuse follows expandFor for the same node, as the engine calls them" in {
    val (expansion, calls) = counting()
    val node = (10, "v")
    val offered = expansion.expandFor(node)
    expansion.reuse(node) shouldBe theSameInstanceAs(offered)
    calls() shouldBe 1
  }

  it should "expand afresh, and correctly, when reuse is asked about another node" in {
    val (expansion, calls) = counting()
    expansion.expandFor((10, "v"))
    expansion.reuse((20, "w")) shouldBe List((21, "wa"), (22, "wb"))
    calls() shouldBe 2
  }

  it should "compare nodes by reference, so an equal but distinct node is expanded afresh" in {
    val (expansion, calls) = counting()
    val node = (10, "v")
    val twin = (10, new String("v"))
    twin shouldBe node
    twin should not be theSameInstanceAs(node)
    expansion.expandFor(node)
    expansion.reuse(twin) shouldBe List((11, "va"), (12, "vb"))
    calls() shouldBe 2
  }

  it should "expand when reuse is asked before anything was expanded" in {
    val (expansion, calls) = counting()
    expansion.reuse((10, "v")) shouldBe List((11, "va"), (12, "vb"))
    calls() shouldBe 1
  }

  it should "not remember what reuse expanded" in {
    val (expansion, calls) = counting()
    val first = (10, "v")
    val other = (20, "w")
    expansion.expandFor(first)
    expansion.reuse(other)
    expansion.reuse(first) shouldBe List((11, "va"), (12, "vb"))
    calls() shouldBe 2
  }
