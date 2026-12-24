/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.util

import scala.util.Random

/**
 * The integers `from until until`, in random order (#235).
 *
 * This is `RandomArrayIterator`'s incremental Fisher–Yates over a range of `Int`s, without boxing
 * them into a buffer. `VertexIndex` uses it to walk one vertex's slice of its flat adjacency
 * arrays in a random order, as `Unordered.randomIterator` does for a vertex's adjacency set.
 *
 * Each `next` draws once from `random` and swaps, so taking only the first few elements costs only
 * those draws.
 *
 * @param from   the first integer, inclusive.
 * @param until  the last integer, exclusive.
 * @param random the generator determining the order.
 */
private[gryphon] final class ShuffledRange(from: Int, until: Int)(using random: Random) extends Iterator[Int]:

  // Burn one value first, as RandomIterator does, and for its reason: the first output of a
  // freshly seeded java.util.Random is nearly a linear function of the seed. Without this, a
  // traversal's first shuffle, of the start vertex's adjacencies, barely varied over nearby seeds:
  // for two adjacencies it was the same for every seed from 0 to 19, which MSTResultSpec caught.
  random.nextLong(): Unit

  private val slots: Array[Int] = Array.range(from, until)
  private var remaining: Int = slots.length

  def hasNext: Boolean = remaining > 0

  def next(): Int =
    if remaining == 0 then throw new NoSuchElementException("ShuffledRange.next on an exhausted iterator")
    val i = random.nextInt(remaining)
    val last = remaining - 1
    val slot = slots(i)
    slots(i) = slots(last)
    remaining = last
    slot
