package com.phasmidsoftware.gryphon.util

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.Random

class RandomIteratorSpec extends AnyFlatSpec with Matchers {

  behavior of "RandomIterator"

  private val list = List(1, 2, 3, 4, 5)

  // -------------------------------------------------------------------------
  // Pinned orders. These say nothing about correctness: they catch an accidental change to the
  // order a seed produces, which callers who pin a seed (#131) would see.
  //
  // #210 replaced the ListBuffer removal with an incremental Fisher-Yates shuffle, and only seed
  // 2's order changed (it was 1, 2, 3, 5, 4). The two agree whenever the drawn index is one of
  // the last two remaining slots -- moving the last element into the gap and closing the gap up
  // then leave the same list -- and seeds 0 and 1 happen to draw that way at every step.
  // -------------------------------------------------------------------------

  it should "iterator 0" in {
    implicit val random: Random = new scala.util.Random(0)
    val iterator = RandomIterator(list)
    iterator.toList shouldBe List(5, 3, 4, 1, 2)
    iterator.hasNext shouldBe false
  }

  it should "iterator 1" in {
    implicit val random: Random = new scala.util.Random(1)
    RandomIterator(list).toList shouldBe List(3, 2, 5, 1, 4)
  }

  it should "iterator 2" in {
    implicit val random: Random = new scala.util.Random(2)
    RandomIterator(list).toList shouldBe List(1, 5, 4, 2, 3)
  }

  // -------------------------------------------------------------------------
  // Properties, which hold for every seed
  // -------------------------------------------------------------------------

  it should "return every element exactly once" in {
    for seed <- 0 until 50 do
      implicit val random: Random = new scala.util.Random(seed)
      val xs = (1 to 40).toList
      RandomIterator(xs).toList.sorted shouldBe xs
  }

  it should "keep duplicates, since its input may be a bag" in {
    implicit val random: Random = new scala.util.Random(7)
    RandomIterator(List(1, 1, 2, 2, 2)).toList.sorted shouldBe List(1, 1, 2, 2, 2)
  }

  it should "be empty, and refuse next, on an empty input" in {
    implicit val random: Random = new scala.util.Random(0)
    val iterator = RandomIterator(Nil)
    iterator.hasNext shouldBe false
    a[NoSuchElementException] should be thrownBy iterator.next()
  }

  it should "produce every permutation of three elements about equally often" in {
    // 60,000 draws, 6 permutations: each expected 10,000 times, standard deviation about 91. A
    // bound of 460 is five sigma, so a fair shuffle essentially never fails it. The classic
    // mistake -- drawing from all k slots instead of the r remaining -- gives each permutation
    // 4/27 or 5/27 instead of 1/6, about 1,100 away, so it fails every time. At 6,000 draws it
    // would have been only 111 away, inside the noise: hence the size.
    //
    // One generator for all draws rather than a seed per draw: nearby seeds give correlated first
    // outputs (see the class comment), and one stream is what a traversal actually consumes.
    implicit val random: Random = new scala.util.Random(42)
    val counts = (0 until 60000).map(_ => RandomIterator(List('a', 'b', 'c')).mkString)
            .groupBy(identity).view.mapValues(_.size).toMap
    counts.keySet shouldBe Set("abc", "acb", "bac", "bca", "cab", "cba")
    for (p, n) <- counts do withClue(s"$p: ") { n shouldBe 10000 +- 460 }
  }
}
