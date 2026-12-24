/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

import com.phasmidsoftware.gryphon.util.ShuffledRange
import scala.util.Random

/**
 * A graph's vertices numbered `0 … n-1`, with its adjacencies in compressed form (#235).
 *
 * ==Why it exists==
 *
 * A weighted traversal spends most of its time in lookups keyed by vertex: the visited set, the
 * queue's position index, the cheapest known edge into each vertex, and the vertex's own
 * adjacencies. Each lookup follows a pointer to a vertex key and another to a map node, so the
 * cost is memory traffic rather than hashing as such. Numbering the vertices once lets all four
 * become array reads.
 *
 * The numbering is internal. A traversal maps `start` to its number once, works in numbers, and
 * maps each number back through [[vertex]] (an array read) when it reports a result. Callers
 * never see a number.
 *
 * ==Layout==
 *
 * The adjacencies are stored as compressed sparse rows. Vertex `i`'s adjacencies occupy slots
 * `offsets(i) until offsets(i + 1)` of two parallel arrays: `farEnds`, the number of the vertex
 * each adjacency leads to, and `adjacencyAt`, the adjacency itself, so that a traversal still
 * sees the graph's own edges. The far end is `Adjacency.vertex`, which for an undirected edge is
 * already the end away from `i`, so it is numbered here, once, rather than once per traversal.
 *
 * An adjacency whose far end is not a vertex of the map is left out. Every way of adding an edge
 * makes both its ends vertices, so this does not happen for edges.
 *
 * ==Order==
 *
 * [[adjacencies]] walks a vertex's slots in random order, drawn from the caller's `Random`, as
 * `Unordered.randomIterator` does. For a given seed the order differs from that one's, so where
 * several paths cost the same, the one recorded can differ from a traversal that does not use
 * the index.
 *
 * One index is built per `VertexMap`, lazily, the first time a traversal asks for it. Maps are
 * immutable, so it never goes stale.
 *
 * @param vertices    the vertices, boxed, in number order.
 * @param numbers     each vertex's number.
 * @param offsets     where each vertex's row of adjacencies starts, plus one past the end.
 * @param farEnds     each adjacency's far end, by number.
 * @param adjacencyAt each adjacency.
 * @tparam V the vertex type.
 */
private[gryphon] final class VertexIndex[V] private (vertices: Array[Any], numbers: Map[V, Int], offsets: Array[Int], farEnds: Array[Int], adjacencyAt: Array[Any]):

  /** The number of vertices. */
  def size: Int = vertices.length

  /**
   * The number of `v`.
   *
   * @param v a vertex.
   * @return its number, or `None` if `v` is not a vertex of the map.
   */
  def numberOf(v: V): Option[Int] = numbers.get(v)

  /**
   * The vertex numbered `i`.
   *
   * @param i a number, `0 until size`.
   * @return the vertex.
   */
  def vertex(i: Int): V = vertices(i).asInstanceOf[V]

  /**
   * Vertex `i`'s adjacencies, each with the number of the vertex it leads to, in random order.
   *
   * @param i      a number, `0 until size`.
   * @param random the generator determining the order.
   * @return the pairs of far-end number and adjacency.
   */
  def adjacencies(i: Int)(using random: Random): Iterator[(Int, Adjacency[V])] =
    ShuffledRange(offsets(i), offsets(i + 1)).map(s => farEnds(s) -> adjacencyAt(s).asInstanceOf[Adjacency[V]])

private[gryphon] object VertexIndex:

  /**
   * Numbers the vertices of `map` and lays out its adjacencies.
   *
   * Vertices are numbered in the map's own iteration order. Adjacencies whose far end is not a
   * vertex of the map are left out.
   *
   * @param map the vertex map to number.
   * @tparam V the vertex type.
   * @return the index.
   */
  def apply[V](map: Map[V, Vertex[V]]): VertexIndex[V] =
    // Boxed, so no ClassTag is needed for V.
    val vertices: Array[Any] = map.keys.toArray[Any]
    val numbers: Map[V, Int] = vertices.iterator.zipWithIndex.map((v, i) => v.asInstanceOf[V] -> i).toMap
    // Each vertex's adjacencies with their far ends numbered: the rows the arrays lay end to end.
    val rows: Array[Array[(Int, Adjacency[V])]] =
      vertices.map(v => map(v.asInstanceOf[V]).adjacencies.iterator.flatMap(a => numbers.get(a.vertex).map(_ -> a)).toArray)
    new VertexIndex(vertices, numbers, rows.scanLeft(0)(_ + _.length), rows.flatMap(_.map(_._1)), rows.flatMap(_.map(_._2: Any)))
