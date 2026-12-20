package com.phasmidsoftware.gryphon.core

import org.scalatest.Assertion
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

/**
 * Adding to an `Unordered` adds one element; it does not rebuild the collection (#224).
 *
 * Every edge added to a graph goes through `Unordered.+`, so when each addition copied the whole
 * collection, building a vertex of degree d cost O(d²) — invisible at degree 4, and over half of a
 * profiled run at degree 30.
 */
class UnorderedAdditionSpec extends AnyFlatSpec with Matchers {

  /** Median time, in nanoseconds, of `n` additions to `empty`, over five runs. */
  private def timeAdditions(empty: Unordered[Int], n: Int): Long =
    val times = for _ <- 1 to 5 yield
      val start = System.nanoTime()
      val u = (1 to n).foldLeft(empty)(_ + _)
      val elapsed = System.nanoTime() - start
      u.contains(n) shouldBe true
      elapsed
    times.sorted.apply(2)

  /**
   * Four times the additions should take about four times as long. A rebuild on every addition
   * takes about sixteen times, so the threshold of eight separates them with room for noise.
   */
  private def checkLinear(empty: Unordered[Int]): Assertion =
    timeAdditions(empty, 20000): Unit // warm up the JIT
    val small = timeAdditions(empty, 5000)
    val large = timeAdditions(empty, 20000)
    (large.toDouble / small) should be < 8.0

  behavior of "Unordered_Set.+"

  it should "take time linear in the number of additions" in {
    checkLinear(Unordered_Set.empty[Int])
  }

  it should "add to the set it was given, not a copy of it" in {
    // The override relies on toSet[U] being a free widening of an immutable Set.
    val s = Set(1, 2, 3)
    (s.toSet[Any] eq s) shouldBe true
  }

  it should "still hold each element once" in {
    val u = Seq(3, 1, 3, 2, 1).foldLeft(Unordered_Set.empty[Int])(_ + _)
    u.size shouldBe 3
    u.iterator.toSet shouldBe Set(1, 2, 3)
  }

  behavior of "Unordered_Bag.+"

  it should "take time linear in the number of additions" in {
    checkLinear(Unordered_Bag.empty[Int])
  }

  it should "keep duplicates, in insertion order" in {
    val u = Seq(3, 1, 3, 2).foldLeft(Unordered_Bag.empty[Int]: Unordered[Int])(_ + _)
    u.iterator.toList shouldBe List(3, 1, 3, 2)
  }

  it should "keep insertion order when it starts from a List" in {
    val u = Unordered_Bag(List(5, 4)) + 9
    u.iterator.toList shouldBe List(5, 4, 9)
  }

  behavior of "Bag.+"

  it should "keep insertion order" in {
    val b = Seq(2, 7, 2).foldLeft(Bag.empty[Int])(_ + _)
    b.iterator.toList shouldBe List(2, 7, 2)
  }
}
