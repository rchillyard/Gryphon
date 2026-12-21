package com.phasmidsoftware.gryphon.traverse

import scala.collection.mutable

/**
 * The cheapest known way into each vertex a weighted traversal has discovered: the frontier cost
 * and the edge it came by.
 *
 * ==Why it exists (#233)==
 *
 * Until #233 [[WeightedTraversal]] kept this as two parallel maps, `bestCost` and `pred`, which
 * always changed together, and made its decision about each neighbour in a `match` inside
 * `CostUpdate`, where only a whole traversal could test it. Here one map holds a mutable entry
 * per vertex, and the decision lives in [[relax]], tested on its own.
 *
 * This is a matter of clarity, not speed. A relaxation was already one lookup per edge, and the
 * second map was written only on discovery or improvement. What that lookup costs is memory
 * traffic, following a boxed vertex key and a map node per edge, which only vertices numbered by
 * `Int`, with arrays in place of the map, would remove.
 *
 * One instance serves one traversal and is not shared between threads.
 *
 * @param start the vertex the traversal starts from: known at cost `zero`, with no edge.
 * @param zero  the cost of the start vertex.
 * @tparam V the vertex type.
 * @tparam E the cost type, ordered by the `Ordering[E]` in scope.
 * @tparam R the edge type.
 */
private[traverse] final class CheapestEdges[V, E: Ordering, R](start: V, zero: E):

  // The start vertex is the one entry with no edge.
  private final class Entry(var cost: E, var edge: Option[R])

  private val entries: mutable.HashMap[V, Entry] = mutable.HashMap(start -> Entry(zero, None))

  /**
   * Considers reaching `w` at `cost` by `edge`.
   *
   *   - If `w` is new, records `cost` and `edge` for it.
   *   - If `cost` is cheaper than the cost known for `w`, and `open` holds of that known cost and
   *     `w`, records `cost` and `edge` in its place. `open` is the frontier's say: Prim can offer a
   *     settled vertex a cheaper edge, and its predecessor must not change.
   *   - Otherwise changes nothing.
   *
   * @param w    the vertex reached.
   * @param cost the frontier cost of reaching it this way.
   * @param edge the edge it is reached by.
   * @param open whether a vertex, known at a cost, is still on the frontier. It is a function of
   *             both, rather than a closure over `w`, so a caller can build it once for many calls.
   */
  def relax(w: V, cost: E, edge: R)(open: (E, V) => Boolean): Unit =
    entries.get(w) match
      case None =>
        entries.update(w, Entry(cost, Some(edge)))
      case Some(entry) if summon[Ordering[E]].lt(cost, entry.cost) && open(entry.cost, w) =>
        entry.cost = cost
        entry.edge = Some(edge)
      case _ =>
        ()

  /**
   * The edge of the cheapest known way into `v`.
   *
   * @param v a vertex.
   * @return the edge, or `None` if `v` is the start vertex or has not been discovered.
   */
  def edgeTo(v: V): Option[R] =
    entries.get(v).flatMap(_.edge)

  /**
   * The cheapest known cost of reaching `v`.
   *
   * @param v a vertex.
   * @return the cost, or `None` if `v` has not been discovered.
   */
  def costOf(v: V): Option[E] =
    entries.get(v).map(_.cost)
