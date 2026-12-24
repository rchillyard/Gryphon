/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.util

import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers
import scala.util.Random

class ShuffledRangeSpec extends AnyFlatSpec with Matchers:

  behavior of "ShuffledRange"

  it should "give every integer of the range exactly once" in {
    given Random = Random(1)
    ShuffledRange(5, 25).toSeq.sorted shouldBe (5 until 25)
  }

  it should "give nothing for an empty range, and throw when exhausted" in {
    given Random = Random(1)
    val r = ShuffledRange(3, 3)
    r.hasNext shouldBe false
    a[NoSuchElementException] should be thrownBy r.next()
  }

  it should "repeat itself for one seed, and vary over seeds" in {
    def order(seed: Int): Seq[Int] =
      given Random = Random(seed)
      ShuffledRange(0, 20).toSeq

    order(7) shouldBe order(7)
    (0 until 10).map(order).distinct.size should be > 1
  }
