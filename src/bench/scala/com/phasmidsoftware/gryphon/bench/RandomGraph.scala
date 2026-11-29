/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.bench

import com.phasmidsoftware.gryphon.adjunct.{DirectedGraph, UndirectedGraph}
import com.phasmidsoftware.gryphon.core.*
import scala.annotation.tailrec
import scala.util.Random

/**
 * Generates Erdos-Renyi random graphs, `G(n, p)`, for benchmarking. See #194.
 *
 * ==What this is for, and what it is not for==
 *
 * This is '''not''' the generator behind the four `Scale` fixtures. That one lives as a Python
 * script in `src/it/resources/scale/README.md`, writes `.graph` files, and guarantees
 * connectivity and acyclicity '''by construction''' — a spanning tree or a spanning path first,
 * then random edges — precisely so that a test asserting `isConnected` is checking the library
 * rather than the generator's luck.
 *
 * This generator makes no such guarantee, because `G(n, p)` is a model in which connectivity is
 * an outcome. Use it to measure how an algorithm behaves as `n` and density vary. Do '''not'''
 * use it to produce a fixture that some test then assumes is connected.
 *
 * ==Isolated vertices are dropped, and that is visible in `order`==
 *
 * A graph is assembled here from triplets, and a vertex that drew no edge appears in no triplet,
 * so `graph.order` is the number of '''non-isolated''' vertices and can be less than `n`. There
 * is no way to put them back: `Graph.addVertex` returns `Graph[V]` rather than the subtype, so
 * a vertex cannot be added to an `UndirectedGraph` without a cast.
 *
 * The expected shortfall is `n * (1 - p)^(n-1)`, or about `n * exp(-d)` for mean degree `d`.
 * That is 0.05 vertices at `n = 1000, d = 10`, and 135 at `n = 1000, d = 2`. So it is negligible
 * for dense benchmarks and emphatically not negligible for sparse ones: if a benchmark's `n`
 * must be exact, check `order` and say so in its output rather than assuming.
 *
 * ==Cost==
 *
 * Edge selection is Batagelj-Brandes, which draws a geometric skip between successive present
 * edges and so costs `O(n + m)` rather than the `O(n^2)` of testing every candidate pair. At
 * `n = 10,000` that is the difference between 50 million draws and roughly `m` of them.
 */
object RandomGraph:

  /**
   * How dense the generated graph should be, expressed either way round.
   *
   * An enum rather than two overloads because `(Int, Double)` cannot be overloaded twice, and
   * because the conversion between the two is worth having in exactly one place.
   */
  enum Density:
    /** Each candidate edge is present independently with probability `p`. */
    case Probability(p: Double)

    /**
     * The probability is chosen to give a mean degree of `d`.
     *
     * For an undirected graph and for a DAG this is the mean degree outright. For a digraph,
     * where each ordered pair is a separate candidate, it is the mean '''out'''-degree, and the
     * mean total degree is twice `d`. That asymmetry is the reason this is an enum: it is a
     * footgun better encoded than documented.
     */
    case MeanDegree(d: Double)

    /**
     * The edge probability this density implies over `n` vertices.
     *
     * Each vertex has `n - 1` possible partners, so mean degree `d` means `p = d / (n - 1)`.
     *
     * @param n the number of vertices.
     * @return the probability, in [0, 1].
     */
    def probability(n: Int): Double = this match
      case Probability(p) =>
        require(p >= 0.0 && p <= 1.0, s"RandomGraph: probability must be in [0, 1], not $p")
        p
      case MeanDegree(d) =>
        require(d >= 0.0, s"RandomGraph: mean degree must not be negative, but is $d")
        if n <= 1 then 0.0
        else
          val p = d / (n - 1)
          require(p <= 1.0, s"RandomGraph: mean degree $d is impossible on $n vertices (max ${n - 1})")
          p

  /**
   * The default edge weight: uniform on [0.01, 1.0), matching the `Scale` fixtures so that
   * timings taken here are comparable with timings taken there.
   *
   * @param r the generator.
   * @return a weight.
   */
  def defaultWeight(r: Random): Double = 0.01 + r.nextDouble() * 0.99

  /**
   * An undirected `G(n, p)` graph on the vertices `0` until `n`.
   *
   * `random` is an explicit parameter with '''no default''', deliberately. #131 was exactly a
   * `using random: Random = Random()` that fell silently to its default where the caller
   * believed they had pinned a seed, and a generator whose seed can go missing unnoticed is
   * worse than no generator. Pass `Random(seed)` and the graph is reproducible.
   *
   * @param n       the number of vertices; `order` may be smaller — see the class comment.
   * @param density the edge probability, or the mean degree.
   * @param random  the generator; pass a seeded one for a reproducible graph.
   * @param weight  how each edge's weight is drawn.
   * @return an undirected weighted graph, not guaranteed connected.
   */
  def undirected(n: Int, density: Density, random: Random, weight: Random => Double = defaultWeight): UndirectedGraph[Int, Double] =
    // The type ascription is load-bearing: `Undirected` infers as `Undirected.type`, and
    // `triplesToTryGraph` wants `EdgeType`.
    val triplets: Seq[Triplet[Int, Double, EdgeType]] = unorderedPairs(n, density.probability(n), random)
            .map((a, b) => Triplet(a, b, Some(weight(random)), Undirected))
    UndirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(triplets).get

  /**
   * A directed `G(n, p)` graph on the vertices `0` until `n`, which will usually contain cycles.
   *
   * Each of the `n * (n - 1)` ordered pairs is a candidate, so `MeanDegree(d)` here sets the mean
   * '''out'''-degree to `d` and the mean total degree to `2 * d`.
   *
   * @param n       the number of vertices; `order` may be smaller — see the class comment.
   * @param density the edge probability, or the mean out-degree.
   * @param random  the generator; pass a seeded one for a reproducible graph.
   * @param weight  how each edge's weight is drawn.
   * @return a directed weighted graph, not guaranteed acyclic and not guaranteed connected.
   */
  def directed(n: Int, density: Density, random: Random, weight: Random => Double = defaultWeight): DirectedGraph[Int, Double] =
    val triplets: Seq[Triplet[Int, Double, EdgeType]] = orderedPairs(n, density.probability(n), random)
            .map((a, b) => Triplet(a, b, Some(weight(random)), Directed))
    DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(triplets).get

  /**
   * A random DAG on the vertices `0` until `n`.
   *
   * Every edge runs from a lower-numbered vertex to a higher-numbered one, so the graph is
   * acyclic '''by construction''' and `0 until n` is itself one of its topological orders. That
   * is the same device the `Scale` fixture generator uses, and it is the only guarantee this
   * class makes — connectivity is still an outcome, not a promise.
   *
   * Note that the candidate set is the same as `undirected`: one of each unordered pair, oriented
   * upwards. So `MeanDegree(d)` means a mean total degree of `d`, as it does for `undirected`,
   * and not the out-degree reading that `directed` takes.
   *
   * @param n       the number of vertices; `order` may be smaller — see the class comment.
   * @param density the edge probability, or the mean degree.
   * @param random  the generator; pass a seeded one for a reproducible graph.
   * @param weight  how each edge's weight is drawn.
   * @return a directed acyclic weighted graph, not guaranteed connected.
   */
  def dag(n: Int, density: Density, random: Random, weight: Random => Double = defaultWeight): DirectedGraph[Int, Double] =
    val triplets: Seq[Triplet[Int, Double, EdgeType]] = unorderedPairs(n, density.probability(n), random)
            .map((a, b) => Triplet(math.min(a, b), math.max(a, b), Some(weight(random)), Directed))
    DirectedGraph.triplesToTryGraph[Int, Double](Vertex.createWithSet)(triplets).get

  /**
   * The number of candidate edges, as a `Long` because `n * (n - 1)` overflows `Int` beyond
   * about 46,000 vertices. Exposed so that a spec can state the expected edge count.
   *
   * @param n        the number of vertices.
   * @param ordered  true for the digraph model, where each ordered pair is a candidate.
   * @return the number of candidate edges.
   */
  def candidateEdges(n: Int, ordered: Boolean): Long =
    val pairs = n.toLong * (n.toLong - 1) / 2
    if ordered then pairs * 2 else pairs

  /**
   * Batagelj-Brandes edge selection over the unordered pairs `(v, w)` with `0 <= w < v < n`.
   *
   * Rather than testing each of the `n(n-1)/2` candidates, this draws the gap to the next
   * present edge from the geometric distribution that the independent coin flips induce:
   * `skip = floor(log(1 - U) / log(1 - p))`. The cost is therefore proportional to the number
   * of edges actually produced, which is what makes `n` in the tens of thousands tractable.
   *
   * `w` is a `Long`: for very small `p` a single skip can exceed `Int.MaxValue`, and in `Int`
   * arithmetic that would wrap round to a negative index instead of ending the walk.
   *
   * @param n the number of vertices.
   * @param p the edge probability.
   * @param r the generator.
   * @return the selected pairs.
   */
  private def unorderedPairs(n: Int, p: Double, r: Random): Seq[(Int, Int)] =
    if n < 2 || p <= 0.0 then Seq.empty
    else if p >= 1.0 then for v <- 1 until n; w <- 0 until v yield (v, w)
    else
      val logQ = math.log(1.0 - p)

      // Subtract the current row's width and move to the next row, exactly as the published
      // algorithm's inner `while (w >= v && v < n) { w -= v; v += 1 }` does.
      @tailrec
      def advance(v: Int, w: Long): (Int, Long) =
        if w >= v && v < n then advance(v + 1, w - v) else (v, w)

      @tailrec
      def loop(v: Int, w: Long, acc: List[(Int, Int)]): List[(Int, Int)] =
        if v >= n then acc
        else
          val skipped = w + 1 + math.floor(math.log(1.0 - r.nextDouble()) / logQ).toLong
          advance(v, skipped) match
            case (v2, _) if v2 >= n => acc
            case (v2, w2) => loop(v2, w2, (v2, w2.toInt) :: acc)

      loop(1, -1L, Nil).reverse

  /**
   * Batagelj-Brandes edge selection over the ordered pairs, the diagonal discarded.
   *
   * The walk runs over all `n * n` ordered pairs and drops the `n` self-loops as it meets them.
   * Dropping rather than avoiding them is what keeps the model right: each of the `n(n-1)` real
   * candidates is still present independently with probability `p`, and the diagonal simply
   * never contributes.
   *
   * @param n the number of vertices.
   * @param p the edge probability.
   * @param r the generator.
   * @return the selected ordered pairs.
   */
  private def orderedPairs(n: Int, p: Double, r: Random): Seq[(Int, Int)] =
    if n < 2 || p <= 0.0 then Seq.empty
    else if p >= 1.0 then for v <- 0 until n; w <- 0 until n if v != w yield (v, w)
    else
      val logQ = math.log(1.0 - p)

      @tailrec
      def advance(v: Int, w: Long): (Int, Long) =
        if w >= n && v < n then advance(v + 1, w - n) else (v, w)

      @tailrec
      def loop(v: Int, w: Long, acc: List[(Int, Int)]): List[(Int, Int)] =
        if v >= n then acc
        else
          val skipped = w + 1 + math.floor(math.log(1.0 - r.nextDouble()) / logQ).toLong
          advance(v, skipped) match
            case (v2, _) if v2 >= n => acc
            case (v2, w2) if v2.toLong == w2 => loop(v2, w2, acc) // a self-loop: discard it
            case (v2, w2) => loop(v2, w2, (v2, w2.toInt) :: acc)

      loop(0, -1L, Nil).reverse
