package com.phasmidsoftware.gryphon.traverse

import scala.collection.mutable

/**
 * The cheapest known way into each node a weighted traversal has discovered: the frontier cost
 * and the edge it came by.
 *
 * ==Why it exists (#233)==
 *
 * Until #233 [[WeightedTraversal]] kept this as two parallel maps, `bestCost` and `pred`, which
 * always changed together, and made its decision about each neighbour in a `match` inside
 * `CostUpdate`, where only a whole traversal could test it. Here one table holds the cost and the
 * edge per node, and the decision lives in [[relax]], tested on its own.
 *
 * ==Two backings (#235)==
 *
 * A traversal's nodes are either the graph's own vertices or their numbers (see [[FrontierNodes]]),
 * and the table has a backing for each. [[CheapestEdges.hashed]] keys a hash map by node, which
 * works for any node type. [[CheapestEdges.indexed]] keeps arrays indexed by number, so a
 * relaxation is an array read rather than a hash lookup, which is what #235 is for. The two make
 * the same decisions; `CheapestEdgesSpec` runs the same tests against both.
 *
 * One instance serves one traversal and is not shared between threads.
 *
 * @tparam N the node type: a vertex, or a vertex's number.
 * @tparam E the cost type.
 * @tparam R the edge type.
 */
private[traverse] trait CheapestEdges[N, E, R]:

  /**
   * Considers reaching `w` at `cost` by `edge`.
   *
   *   - If `w` is new, records `cost` and `edge` for it.
   *   - If `cost` is cheaper than the cost known for `w`, and `open` holds of that known cost and
   *     `w`, records `cost` and `edge` in its place. `open` is the frontier's say: Prim can offer a
   *     settled vertex a cheaper edge, and its predecessor must not change.
   *   - Otherwise changes nothing.
   *
   * @param w    the node reached.
   * @param cost the frontier cost of reaching it this way.
   * @param edge the edge it is reached by.
   * @param open whether a node, known at a cost, is still on the frontier. It is a function of
   *             both, rather than a closure over `w`, so a caller can build it once for many calls.
   */
  def relax(w: N, cost: E, edge: R)(open: (E, N) => Boolean): Unit

  /**
   * The edge of the cheapest known way into `n`.
   *
   * @param n a node.
   * @return the edge, or `None` if `n` is the start node or has not been discovered.
   */
  def edgeTo(n: N): Option[R]

  /**
   * The cheapest known cost of reaching `n`.
   *
   * @param n a node.
   * @return the cost, or `None` if `n` has not been discovered.
   */
  def costOf(n: N): Option[E]

private[traverse] object CheapestEdges:

  /**
   * A table keyed by node in a hash map: for the direct form, whose nodes are the vertices.
   *
   * @param start the node the traversal starts from: known at cost `zero`, with no edge.
   * @param zero  the cost of the start node.
   */
  def hashed[N, E: Ordering, R](start: N, zero: E): CheapestEdges[N, E, R] =
    HashedCheapestEdges(start, zero)

  /**
   * A table in arrays indexed by number: for numbered nodes `0 until size`.
   *
   * @param size  the number of nodes.
   * @param start the node the traversal starts from: known at cost `zero`, with no edge.
   * @param zero  the cost of the start node.
   */
  def indexed[E: Ordering, R](size: Int, start: Int, zero: E): CheapestEdges[Int, E, R] =
    IndexedCheapestEdges(size, start, zero)

/** [[CheapestEdges]] in a hash map keyed by node. */
private final class HashedCheapestEdges[N, E: Ordering, R](start: N, zero: E) extends CheapestEdges[N, E, R]:

  // The start node is the one entry with no edge.
  private final class Entry(var cost: E, var edge: Option[R])

  private val entries: mutable.HashMap[N, Entry] = mutable.HashMap(start -> Entry(zero, None))

  def relax(w: N, cost: E, edge: R)(open: (E, N) => Boolean): Unit =
    entries.get(w) match
      case None =>
        entries.update(w, Entry(cost, Some(edge)))
      case Some(entry) if summon[Ordering[E]].lt(cost, entry.cost) && open(entry.cost, w) =>
        entry.cost = cost
        entry.edge = Some(edge)
      case _ =>
        ()

  def edgeTo(n: N): Option[R] = entries.get(n).flatMap(_.edge)

  def costOf(n: N): Option[E] = entries.get(n).map(_.cost)

/**
 * [[CheapestEdges]] in three arrays indexed by node number.
 *
 * `known` says which slots hold anything; `costs` and `edges` are read only where it does, so an
 * unwritten slot is never seen. The start node is known, with no edge, which is why [[edgeTo]]
 * excludes it rather than storing an `Option` per slot.
 */
private final class IndexedCheapestEdges[E: Ordering, R](size: Int, start: Int, zero: E) extends CheapestEdges[Int, E, R]:

  private val known: Array[Boolean] = new Array(size)
  private val costs: Array[Any] = new Array(size)
  private val edges: Array[Any] = new Array(size)

  known(start) = true
  costs(start) = zero

  private def record(w: Int, cost: E, edge: R): Unit =
    known(w) = true
    costs(w) = cost
    edges(w) = edge

  def relax(w: Int, cost: E, edge: R)(open: (E, Int) => Boolean): Unit =
    costOf(w) match
      case None =>
        record(w, cost, edge)
      case Some(old) if summon[Ordering[E]].lt(cost, old) && open(old, w) =>
        record(w, cost, edge)
      case _ =>
        ()

  def edgeTo(n: Int): Option[R] =
    if known(n) && n != start then Some(edges(n).asInstanceOf[R]) else None

  def costOf(n: Int): Option[E] =
    if known(n) then Some(costs(n).asInstanceOf[E]) else None
