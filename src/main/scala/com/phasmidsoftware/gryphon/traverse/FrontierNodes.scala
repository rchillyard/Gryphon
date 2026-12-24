/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.traverse

import com.phasmidsoftware.gryphon.core.{Adjacency, GraphException, Graph, Traversable, VertexIndex, VertexMap}
import com.phasmidsoftware.visitor.core.NodeIdentity
import scala.util.Random

/**
 * How a weighted traversal names a graph's vertices on its frontier (#235).
 *
 * [[WeightedTraversal]] is written once, over a node type `N`, and this says what `N` is:
 *
 *  - [[FrontierNodes.direct]]: the nodes are the vertices themselves. The queue's index, the
 *    visited set and [[CheapestEdges]] are keyed by vertex, and adjacencies come from
 *    `Traversable.filteredAdjacencies`. This is how every weighted traversal worked until #235,
 *    and it is what `WeightedTraversal.runDirect` asks for: every step is in terms of the graph's
 *    own vertices, which makes it the clearer one to read and the reference the other is tested
 *    against.
 *  - [[FrontierNodes.indexed]]: the nodes are the vertices' numbers in the graph's
 *    [[VertexIndex]]. The queue's index and the visited set are arrays (Visitor's
 *    `bySecondDense`), so is `CheapestEdges`, and adjacencies come from the index's compressed
 *    arrays. No vertex is hashed during the traversal, only `start`, once.
 *
 * Either way the traversal reports in vertices. The goal, the heuristic and the edge rules are
 * given [[vertex]]`(n)`, an array read for numbers, and the result is keyed by vertex.
 *
 * @tparam V the vertex type.
 * @tparam N the node type.
 */
private[traverse] trait FrontierNodes[V, N]:

  /**
   * The node of the start vertex.
   *
   * @param v the start vertex.
   * @return its node.
   * @throws GraphException if `v` is not a vertex of the graph.
   */
  def node(v: V): N

  /**
   * The vertex of node `n`.
   *
   * @param n a node.
   * @return its vertex.
   */
  def vertex(n: N): V

  /**
   * The identity a frontier of `(cost, node)` elements uses, so that the queue and the visited
   * set agree about which elements are the same node.
   */
  def identity[E]: NodeIdentity[(E, N)]

  /**
   * Node `n`'s adjacencies, each with the node it leads to, in an order drawn from `random`.
   *
   * @param n      a node.
   * @param random the generator determining the order.
   * @return the pairs of far-end node and adjacency.
   */
  def adjacencies(n: N)(using random: Random): Iterator[(N, Adjacency[V])]

  /**
   * An empty table of the cheapest known edges into each node, with `start` known at `zero`.
   *
   * @param start the start node.
   * @param zero  its cost.
   */
  def cheapestEdges[E: Ordering, R](start: N, zero: E): CheapestEdges[N, E, R]

private[traverse] object FrontierNodes:

  /**
   * The numbered nodes of `graph`, if it has a vertex index; otherwise its vertices.
   *
   * Every graph in this library is backed by a `VertexMap` and so has one. A `Traversable`
   * implemented elsewhere may not, and is traversed directly.
   *
   * @param graph the graph to be traversed.
   * @return the nodes `WeightedTraversal.run` uses.
   */
  def of[V](graph: Traversable[V]): FrontierNodes[V, ?] = graph match
    case g: Graph[V] @unchecked => indexed(g.vertexMap.index)
    case m: VertexMap[V] @unchecked => indexed(m.index)
    case _ => direct(graph)

  /**
   * The vertices of `graph`, as nodes.
   *
   * @param graph the graph to be traversed.
   */
  def direct[V](graph: Traversable[V]): FrontierNodes[V, V] = DirectNodes(graph)

  /**
   * The numbers of `index`'s vertices, as nodes.
   *
   * @param index the graph's vertex index.
   */
  def indexed[V](index: VertexIndex[V]): FrontierNodes[V, Int] = IndexedNodes(index)

/** [[FrontierNodes]] whose nodes are the vertices. */
private final class DirectNodes[V](graph: Traversable[V]) extends FrontierNodes[V, V]:

  def node(v: V): V = v

  def vertex(n: V): V = n

  def identity[E]: NodeIdentity[(E, V)] = NodeIdentity.bySecond

  def adjacencies(n: V)(using random: Random): Iterator[(V, Adjacency[V])] =
    graph.filteredAdjacencies(_ => true)(n).map(a => a.vertex -> a)

  def cheapestEdges[E: Ordering, R](start: V, zero: E): CheapestEdges[V, E, R] =
    CheapestEdges.hashed(start, zero)

/** [[FrontierNodes]] whose nodes are the vertices' numbers in a [[VertexIndex]]. */
private final class IndexedNodes[V](index: VertexIndex[V]) extends FrontierNodes[V, Int]:

  def node(v: V): Int =
    index.numberOf(v).getOrElse(throw GraphException(s"vertex $v not found"))

  def vertex(n: Int): V = index.vertex(n)

  def identity[E]: NodeIdentity[(E, Int)] = NodeIdentity.bySecondDense[E]

  def adjacencies(n: Int)(using random: Random): Iterator[(Int, Adjacency[V])] =
    index.adjacencies(n)

  def cheapestEdges[E: Ordering, R](start: Int, zero: E): CheapestEdges[Int, E, R] =
    CheapestEdges.indexed(index.size, start, zero)
