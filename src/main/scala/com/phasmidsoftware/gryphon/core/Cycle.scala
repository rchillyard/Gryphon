/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.core

/**
 * A cycle in a graph, named by the vertices it passes through.
 *
 * This exists so that an algorithm which cannot answer because the graph has a cycle can say
 * '''which''' cycle, rather than merely that there was one. `docs/textbook-coverage.md` records
 * the same gap twice — `isCyclic` reports whether, not which, where S&W's `DirectedCycle` exposes
 * the cycle, and `bellmanFord` does the same for a negative cycle. `Option` is structurally
 * incapable of closing either; an error channel is not. See #193.
 *
 * ==There is no canonical starting point==
 *
 * `vertices` is the cycle in order, each vertex appearing '''once''', with the edge from the last
 * back to the first closing it — so `Cycle(Seq(3, 6, 0))` is `3 -> 6 -> 0 -> 3`. Which vertex
 * comes first is an artefact of where the search happened to enter the cycle, and carries no
 * meaning. Two instances that are rotations of each other describe the same cycle, and the
 * derived `equals` will nevertheless call them different: compare with `sameCycleAs` when that
 * matters, which in practice means in tests.
 *
 * A self-loop is the degenerate case, `Cycle(Seq(v))`, printing as `v -> v`. Gryphon does not
 * intend to admit self-loops at all — see #86 — but `TopologicalSort.acyclic` deliberately
 * catches one as defence in depth, so the type has to be able to name it.
 *
 * @param vertices the cycle's vertices in order, each once, never empty.
 * @tparam V the vertex attribute type.
 */
case class Cycle[V](vertices: Seq[V]):
  require(vertices.nonEmpty, "Cycle: a cycle passes through at least one vertex")

  /**
   * The number of edges in the cycle, which for a simple cycle is also the number of vertices.
   *
   * @return the length.
   */
  def length: Int = vertices.size

  /**
   * The vertices with the first repeated at the end, so that the closing edge is explicit.
   *
   * @return the closed walk, one longer than `vertices`.
   */
  def closed: Seq[V] = vertices :+ vertices.head

  /**
   * Whether `that` describes the same cycle as this one, up to where it starts.
   *
   * A cycle recovered from a traversal starts wherever the search entered it, which depends on
   * adjacency order and hence on the seed. A test that pinned the starting vertex would be
   * asserting the generator's behaviour rather than the algorithm's.
   *
   * Note that direction '''is''' significant: this is a directed cycle, and the reverse of it is
   * a different walk, usually not one the graph admits at all.
   *
   * @param that the other cycle.
   * @return true if the two are rotations of one another.
   */
  def sameCycleAs(that: Cycle[V]): Boolean =
    length == that.length && vertices.indices.exists(i => that.vertices.drop(i) ++ that.vertices.take(i) == vertices)

  /**
   * The cycle written out, for a message or a log: `3 -> 6 -> 0 -> 3`.
   *
   * @return the closed walk, arrow-separated.
   */
  override def toString: String = closed.mkString(" -> ")
