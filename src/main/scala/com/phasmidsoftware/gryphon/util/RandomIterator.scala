package com.phasmidsoftware.gryphon.util

import scala.collection.mutable
import scala.util.Random

/**
 * A class providing an iterator that iterates through elements of a collection in a random order.
 *
 * The randomness in the iteration order is determined by the implicit `Random` instance provided.
 *
 * ==An incremental Fisher-Yates shuffle==
 *
 * The elements are copied once into a buffer. Each `next` draws a uniform index among the `r`
 * elements not yet returned, returns that element, moves the last remaining element into its
 * slot and drops the last slot. That is Durstenfeld's form of the Fisher-Yates (Knuth) shuffle,
 * performed one step per `next` rather than all at once, so every permutation is equally likely
 * and an iteration that stops early pays only for what it consumed.
 *
 * Until #210 each `next` was `list.remove(random.nextInt(list.size))` on a `ListBuffer`, which
 * walks the list to reach the index: O(k) per element and O(k^2) to drain k of them. Every
 * traversal drains one of these per vertex visited, so the cost grew with degree, and at a mean
 * out-degree of 16 the walk alone was 5% of Dijkstra's time. The draws themselves were never the
 * expense. The same seed gives a different order from before, because the element moved into
 * the gap is the last one rather than the gap being closed up.
 *
 * @tparam T the type of elements contained in the iterator.
 * @param iterable the collection of elements to be iterated in random order.
 * @param random   an implicit `Random` instance used for randomization.
 */
case class RandomIterator[T](private val iterable: Iterable[T])(implicit random: Random) extends Iterator[T] {

  /**
   * Determines whether the iterator has more elements.
   *
   * @return true if there are more elements to iterate through, false otherwise.
   */
  def hasNext: Boolean =
    remaining.hasNext

  /**
   * Returns the next randomly selected element. O(1).
   *
   * The element is chosen randomly using the provided implicit `Random` instance.
   *
   * @return the next randomly selected element of type `T`.
   * @throws NoSuchElementException if the collection is empty.
   */
  def next(): T =
    remaining.next()

  // Burn the first value, to avoid an initial bias in the sequence.
  //
  // Not because the first value is the seed — it is not; java.util.Random scrambles the seed on
  // construction. The real problem is that the first output is very nearly a linear function of
  // the seed, which is the usual weakness of a linear congruential generator. Measured on Java 21,
  // `new Random(s).nextInt(100000)` for s = 0..9 gives
  //
  //   41360 48985 26108 33734 71862 79487 56611 64236 2364 9989
  //
  // which steps by +7625 repeatedly, wrapping. The *second* value shows no such structure. So one
  // discarded draw is enough, and it matters here because nearby seeds are a normal thing to use.
  random.nextLong(): Unit

  // Constructed after the burn above, so the first draw it makes is the second from `random`.
  private val remaining: RandomArrayIterator[T] = RandomArrayIterator(mutable.ArrayBuffer.from(iterable))
}

/**
 * The shuffle itself: an iterator that returns the elements of a buffer in random order.
 *
 * Each call to `next()` selects one of the remaining elements uniformly at random, moves the
 * last element into its slot, drops the last slot, and returns the selected element. Both the
 * indexed read and dropping the last slot are O(1) on an `ArrayBuffer`, which is why it is one.
 * The removal strategy does not preserve the order of the supplied buffer.
 *
 * The supplied buffer is mutated in place and is exhausted as iteration proceeds, so it must
 * not be shared. `RandomIterator` gives it a fresh copy.
 *
 * Private to `util`: callers want `RandomIterator`, which owns the copy and burns the first draw.
 *
 * @param buffer the elements not yet returned, in no particular order.
 * @param random the generator each selection is drawn from.
 * @tparam T the element type.
 */
private[util] class RandomArrayIterator[T](buffer: mutable.ArrayBuffer[T])(using random: Random) extends Iterator[T] {
  def hasNext: Boolean = buffer.nonEmpty

  def next(): T = {
    if buffer.isEmpty then throw new NoSuchElementException("RandomIterator.next on an exhausted iterator")
    val i = random.nextInt(buffer.size)
    val last = buffer.size - 1
    val t = buffer(i)
    buffer(i) = buffer(last)
    buffer.dropRightInPlace(1)
    t
  }
}

/**
 * An object providing utility methods for creating and working with `RandomIterator`.
 *
 * The `RandomIterator` is used to iterate over a collection of elements in a random order.
 */
object RandomIterator:

  /**
   * Creates a `RandomIterator` that iterates over the elements of the provided `Iterator` in random order.
   *
   * @param iterator the `Iterator` containing the elements to be iterated in random order.
   * @param random   an implicit `Random` instance used to determine the random order of iteration.
   * @return a `RandomIterator` containing the elements of the input `Iterator` shuffled randomly.
   */
  def apply[T](iterator: Iterator[T])(implicit random: Random): RandomIterator[T] =
    new RandomIterator(iterator.toSeq)
