/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.bench

import com.phasmidsoftware.gryphon.adjunct.DirectedGraph

/**
 * A plain array-based Dijkstra: the baseline `DijkstraBench` measures Gryphon against. See #208.
 *
 * ==Why it is written like this==
 *
 * It is deliberately the program a competent Java student writes, translated: primitive arrays,
 * `while` loops, mutation, no boxing, no typeclasses and no shuffling. The graph is in compressed
 * sparse row form (`offsets`, `targets`, `weights`) and the queue is the indexed binary heap of
 * Sedgewick and Wayne's `IndexMinPQ`, with `decreaseKey`. So this is the style the library's own
 * code rightly avoids, and it is here as a '''yardstick''', not a model. The gap between it and
 * `ShortestPaths.dijkstra` on the same graph is the honest measure of what Gryphon's abstractions
 * cost, and it is also roughly the ceiling for any optimisation of them.
 *
 * It is not a library algorithm and must not become one: it handles `Int` vertices numbered from
 * 0 and `Double` weights, and nothing else.
 */
object ArrayDijkstra:

  /**
   * A directed graph in compressed sparse row form: the arcs out of `v` are at indices
   * `offsets(v)` until `offsets(v + 1)` of `targets` and `weights`.
   *
   * @param n       the number of vertex slots, `0 until n`; a slot no arc touches is harmless.
   * @param offsets `n + 1` entries.
   * @param targets the head of each arc.
   * @param weights the weight of each arc.
   */
  final class Csr(val n: Int, val offsets: Array[Int], val targets: Array[Int], val weights: Array[Double])

  /**
   * Converts a Gryphon digraph to `Csr`. Not timed by the benchmark: the student's program
   * builds its arrays once, too, so the comparison is between the two searches alone.
   *
   * @param g a digraph on vertices in `0 until n`.
   * @param n the number of vertex slots.
   * @return the same arcs, in CSR form.
   */
  def csr(g: DirectedGraph[Int, Double], n: Int): Csr =
    val edges = g.edges.toArray
    val offsets = new Array[Int](n + 1)
    for e <- edges do offsets(e.white + 1) += 1
    for v <- 0 until n do offsets(v + 1) += offsets(v)
    val next = offsets.clone()
    val targets = new Array[Int](edges.length)
    val weights = new Array[Double](edges.length)
    for e <- edges do
      val i = next(e.white)
      targets(i) = e.black
      weights(i) = e.attribute
      next(e.white) = i + 1
    Csr(n, offsets, targets, weights)

  /**
   * Single-source shortest-path distances from `s`.
   *
   * @param g the graph.
   * @param s the source.
   * @return the distance to each vertex, `Double.PositiveInfinity` where unreachable.
   */
  def distances(g: Csr, s: Int): Array[Double] =
    val dist = Array.fill(g.n)(Double.PositiveInfinity)
    val pq = IndexMinPQ(g.n, dist)
    dist(s) = 0.0
    pq.insert(s)
    while !pq.isEmpty do
      val v = pq.delMin()
      var i = g.offsets(v)
      val end = g.offsets(v + 1)
      while i < end do
        val w = g.targets(i)
        val d = dist(v) + g.weights(i)
        if d < dist(w) then
          val queued = pq.contains(w)
          dist(w) = d
          if queued then pq.decreaseKey(w) else pq.insert(w)
        i += 1
    dist

  /**
   * An indexed binary min-heap over `0 until n`, ordered by `keys`, which the caller owns and
   * lowers before calling `decreaseKey`. The heap is 1-based, as in Sedgewick and Wayne.
   */
  private final class IndexMinPQ(n: Int, keys: Array[Double]):
    private val pq = new Array[Int](n + 1) // heap position -> vertex
    private val qp = Array.fill(n)(-1) // vertex -> heap position, or -1
    private var size = 0

    def isEmpty: Boolean = size == 0

    def contains(v: Int): Boolean = qp(v) != -1

    def insert(v: Int): Unit =
      size += 1
      qp(v) = size
      pq(size) = v
      swim(size)

    def decreaseKey(v: Int): Unit = swim(qp(v))

    def delMin(): Int =
      val min = pq(1)
      exch(1, size)
      size -= 1
      sink(1)
      qp(min) = -1
      min

    private def greater(i: Int, j: Int): Boolean = keys(pq(i)) > keys(pq(j))

    private def exch(i: Int, j: Int): Unit =
      val t = pq(i)
      pq(i) = pq(j)
      pq(j) = t
      qp(pq(i)) = i
      qp(pq(j)) = j

    private def swim(k0: Int): Unit =
      var k = k0
      while k > 1 && greater(k / 2, k) do
        exch(k, k / 2)
        k = k / 2

    private def sink(k0: Int): Unit =
      var k = k0
      var done = false
      while !done && 2 * k <= size do
        var j = 2 * k
        if j < size && greater(j, j + 1) then j += 1
        if greater(k, j) then
          exch(k, j)
          k = j
        else done = true
