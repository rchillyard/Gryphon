/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

import com.phasmidsoftware.visitor.core.NodeIdentity

/**
 * Whether a graph's vertices are densely numbered, and so whether a weighted traversal may use
 * Visitor's dense node identity (#242).
 *
 * With `NodeIdentity.bySecondDense`, the traversal's priority queue keeps its position index in
 * an array, and its visited set keeps its stamps in one, so neither hashes a vertex
 * (rchillyard/Visitor#72). Both arrays are as long as the largest vertex number, so the choice
 * cannot be made just because the vertices are `Int`s: a graph whose vertices are ids such as
 * 1,000,000,000 would allocate that much. It is made by looking at the vertices themselves.
 *
 * A graph is densely numbered when every vertex is a non-negative `Int` and the largest is less
 * than twice the vertex count, plus a little slack so that small graphs with gaps still qualify.
 * The arrays are then at most about twice as long as there are vertices.
 */
private[gryphon] object DenseVertices:

  /** Room above twice the vertex count: so that, say, five vertices numbered up to 20 still qualify. */
  val slack: Int = 16

  /**
   * Whether `keys`, a graph's vertices, are densely numbered.
   *
   * @param keys the vertices
   * @return true when there is at least one, all are non-negative `Int`s, and the largest is
   *         less than `2 * keys.size + slack`
   */
  def qualifies(keys: Iterable[Any]): Boolean =
    val largest = keys.foldLeft(Option(-1)) {
      case (Some(max), i: Int) if i >= 0 => Some(math.max(max, i))
      case _ => None
    }
    largest.exists(max => max >= 0 && max < 2 * keys.size + slack)

  /**
   * The node identity for a weighted traversal's `(cost, vertex)` elements over `graph`:
   * `bySecondDense` if the graph knows itself to be densely numbered, `bySecond` otherwise.
   *
   * @param graph the graph to be traversed
   * @tparam E the cost type
   * @tparam V the vertex type
   * @return the identity to declare for the traversal's queue
   */
  def identityFor[E, V](graph: Traversable[V]): NodeIdentity[(E, V)] =
    val dense = graph match
      case g: AbstractGraph[?] => g.denselyNumbered
      case m: VertexMap[?] => m.denselyNumbered
      case _ => false
    // V is Int whenever dense is true: every vertex was checked to be one.
    if dense then NodeIdentity.bySecondDense[E].asInstanceOf[NodeIdentity[(E, V)]]
    else NodeIdentity.bySecond
