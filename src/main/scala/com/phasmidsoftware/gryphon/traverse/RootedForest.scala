package com.phasmidsoftware.gryphon.traverse

import com.phasmidsoftware.gryphon.adjunct.UndirectedEdge
import com.phasmidsoftware.gryphon.core.Edge

/**
  * One step down a [[RootedForest]]: a child vertex together with the edge it hangs by.
  *
  * The child is named rather than left to be read back out of the edge. Recovering it would mean
  * repeating the direction logic at every use site -- `black` for a directed edge, `other(parent)`
  * for an undirected one -- which is exactly the per-caller bookkeeping this view exists to remove.
  *
  * @param child the vertex reached.
  * @param edge  the edge by which it was reached, oriented parent to child for a directed edge.
  * @tparam V the vertex type.
  * @tparam E the edge-attribute type.
  */
case class Branch[V, E](child: V, edge: Edge[V, E])

/**
  * The downward view of a parent map: each vertex against the vertices hanging below it.
  *
  * ==Why this is a forest and not a tree==
  *
  * `Traversable.getConnexions` produces a single tree, and issue #76 was written about that case.
  * But `ConnectedComponents.components` unions one `Connexions` per component into a single value,
  * so `ConnectedResult.connexions` carries '''one root per component''' and is a forest. The same
  * type is therefore a tree on one path and a forest on another, and nothing in it said so.
  *
  * A `root: V` field would have been wrong for the merged value, and an `Option[V]` would have
  * answered `None` for the one case a caller most wants to walk downward -- a silent empty where
  * the honest answer is "there are three of them". So the roots are a `Set`, a tree is the
  * one-root case, and [[isTree]] is how you ask.
  *
  * That also agrees with `dfsAll`, which has been a depth-first '''forest''' since 1.15.0, and with
  * Sedgewick & Wayne, who are primary for vocabulary here (`docs/textbook-coverage.md`).
  *
  * ==Why the parent map is still the stored form==
  *
  * This is a derived view, built from the parent map rather than replacing it, for the same reason
  * `AbstractComponentResult.partition` is derived from the id map: the two cannot drift apart.
  *
  * The parent map answers "how did I reach `v`" in O(1) and "the path from `v` back to the root" in
  * O(depth). Both are worse through a downward structure, and they are the two things callers of
  * these results actually do -- which is why the representation did not change. Walking '''down'''
  * is the operation the parent map is bad at, and it is the only thing this type adds.
  *
  * Construction is O(n) over a traversal that was already at least O(n log n), so a caller who binds
  * it to a `val` pays nothing measurable. A caller who re-derives it inside a loop pays O(n) each
  * time: `Connexions.forest` is a `lazy val` for that reason, while the extension form below is
  * recomputed per call and says so.
  *
  * ==order and size==
  *
  * As everywhere else in this library, `order` counts vertices and `size` counts edges. Note that
  * this deliberately does '''not''' inherit `TraversalResult.size`, which counts vertices -- the
  * trap recorded on `AbstractComponentResult`.
  *
  * @param roots    the vertices reached by no edge: one per component.
  * @param branches each vertex against the branches hanging directly below it. A vertex with no
  *                 children is absent rather than present with an empty sequence.
  * @tparam V the vertex type.
  * @tparam E the edge-attribute type.
  */
case class RootedForest[V, E](roots: Set[V], branches: Map[V, Seq[Branch[V, E]]]) {

  /**
    * Whether this forest is a single tree.
    *
    * An empty forest is '''not''' a tree: it has no root, and answering `true` would make
    * [[root]] an exception waiting to happen.
    *
    * @return true if there is exactly one root.
    */
  def isTree: Boolean = roots.size == 1

  /**
    * The single root, when there is one.
    *
    * @return `Some(v)` if this is a tree, otherwise `None` -- including for an empty forest and
    *         for a genuine forest of several trees, where no single root exists to return.
    */
  def root: Option[V] = if isTree then roots.headOption else None

  /**
    * The branches hanging directly below `v`.
    *
    * @param v the vertex to look below.
    * @return its branches, or an empty sequence if it is a leaf or not in this forest.
    */
  def childrenOf(v: V): Seq[Branch[V, E]] = branches.getOrElse(v, Nil)

  /**
    * Every vertex in the forest: the roots, and everything hanging below them.
    */
  lazy val vertices: Set[V] = roots ++ branches.values.flatten.map(_.child)

  /**
    * The vertices with nothing below them. A root of a singleton tree is a leaf.
    */
  lazy val leaves: Set[V] = vertices.filterNot(branches.contains)

  /**
    * The vertex count.
    */
  lazy val order: Int = vertices.size

  /**
    * The edge count, which for a forest is `order - roots.size`.
    */
  lazy val size: Int = branches.values.map(_.size).sum

  /**
    * The descendants of `v` in pre-order, excluding `v` itself.
    *
    * Lazy, so a caller looking for one vertex in a large subtree does not pay for the rest.
    *
    * @param v the vertex to descend from.
    * @return its descendants, nearest first.
    */
  def descendants(v: V): LazyList[V] =
    childrenOf(v).to(LazyList).flatMap(b => b.child #:: descendants(b.child))
}

object RootedForest {

  /**
    * Builds the downward view of a parent map.
    *
    * The parent of a child is read from the edge that reached it: `other(child)` for an undirected
    * edge and `white` for a directed one. Both cases arise -- `Connexions` normalises to directed
    * edges in `addConnexion`, while `MSTParentMap` holds `Edge[V, E]` and Prim's edges are
    * undirected -- which is why this is done here once rather than at each call site. It is the
    * same discrimination `PrimTraversal.destination` makes, in the opposite direction.
    *
    * @param parentMap each vertex against the edge by which it was reached.
    * @tparam V the vertex type.
    * @tparam E the edge-attribute type.
    * @return the forest, whose roots are the vertices that are a parent but never a child.
    */
  def fromParentMap[V, E](parentMap: Map[V, Edge[V, E]]): RootedForest[V, E] = {
    val parents: Map[V, V] = parentMap.map((child, e) => child -> parentOf(child, e))
    RootedForest(
      roots = parents.values.toSet -- parents.keySet,
      branches = parentMap.toSeq.groupMap((child, _) => parents(child))((child, e) => Branch(child, e))
    )
  }

  /**
    * The vertex on the far side of `edge` from `child`.
    *
    * @param child the vertex whose parent is wanted.
    * @param edge  the edge by which `child` was reached.
    * @tparam V the vertex type.
    * @tparam E the edge-attribute type.
    * @return the parent vertex.
    */
  private[traverse] def parentOf[V, E](child: V, edge: Edge[V, E]): V = edge match {
    case ue: UndirectedEdge[V, E] @unchecked => ue.other(child)
    case e => e.white
  }
}
