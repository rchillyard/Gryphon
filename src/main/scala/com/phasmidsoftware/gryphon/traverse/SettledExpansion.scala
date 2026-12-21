package com.phasmidsoftware.gryphon.traverse

/**
 * The expansion of the node a weighted traversal has just settled, built once and read twice.
 *
 * ==Why it exists (#231)==
 *
 * Visitor's engine asks two questions of each node it settles, through two typeclasses: its
 * `Neighbours` (what to offer the frontier) and then its `CostUpdate` (what bookkeeping to do
 * about those same neighbours). In [[WeightedTraversal]] both answers come from one walk of the
 * node's adjacencies: filter the edges, then compute each neighbour's cost and destination. Until
 * #231 each typeclass made that walk for itself, so every edge of every settled vertex was
 * filtered and costed twice, and the second walk shuffled a second `RandomIterator` for an order
 * nobody needed. That second walk was about half of `CostUpdate`'s time.
 *
 * Here `expandFor` makes the walk and remembers its result together with the node it was made
 * for. `reuse` hands back that result when it is asked about the same node, which is what the
 * engine does: it calls `neighbours(node)` and then `update(frontier, node)` with the same
 * object. Sameness is by reference, not equality, so this is a claim about the engine's call
 * sequence and not about the values. When it is asked about any other node `reuse` expands
 * afresh, so a different call sequence costs time and never correctness.
 *
 * Visitor cannot make this unnecessary on its own: it could hand `CostUpdate` the neighbours it
 * offered, but those are frontier elements, and `CostUpdate` also needs the edge each one came by.
 *
 * One instance serves one traversal and is not shared between threads.
 *
 * @param expand computes the expansion of a node.
 * @tparam N the node type: the frontier element.
 * @tparam X the type of one entry of an expansion.
 */
private[traverse] final class SettledExpansion[N, X](expand: N => List[X]):

  private var lastNode: AnyRef | Null = null
  private var lastExpansion: List[X] = Nil

  /**
   * Expands `n` and remembers the result as the expansion of `n`.
   *
   * @param n the node being expanded.
   * @return the expansion of `n`.
   */
  def expandFor(n: N): List[X] =
    val xs = expand(n)
    lastNode = n.asInstanceOf[AnyRef]
    lastExpansion = xs
    xs

  /**
   * The expansion of `n`: the remembered one if `n` is the very node last passed to
   * [[expandFor]], otherwise a fresh one, which is not remembered.
   *
   * @param n the node whose expansion is wanted.
   * @return the expansion of `n`.
   */
  def reuse(n: N): List[X] =
    if lastNode eq n.asInstanceOf[AnyRef] then lastExpansion else expand(n)
