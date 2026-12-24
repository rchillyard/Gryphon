/*
 * Copyright (c) 2026. Phasmid Software
 */

package com.phasmidsoftware.gryphon.java;

import org.junit.jupiter.api.Test;

import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;

import static org.junit.jupiter.api.Assertions.*;

public class ShortestPathsTest {

    /**
     * Builds the dijkstra.graph test fixture as a WeightedGraph<Integer, Double>.
     * Mirrors the graph loaded from dijkstra.graph in ShortestPathsSpec.scala.
     */
    private static WeightedGraph<Integer, Double> buildDijkstraGraph() {
        WeightedGraph<Integer, Double> g = WeightedGraph.directedWeighted();
        g.addEdge(new WeightedEdge<>(0, 1, 5.0));
        g.addEdge(new WeightedEdge<>(0, 4, 9.0));
        g.addEdge(new WeightedEdge<>(0, 7, 8.0));
        g.addEdge(new WeightedEdge<>(1, 2, 12.0));
        g.addEdge(new WeightedEdge<>(1, 3, 15.0));
        g.addEdge(new WeightedEdge<>(1, 7, 4.0));
        g.addEdge(new WeightedEdge<>(2, 3, 3.0));
        g.addEdge(new WeightedEdge<>(2, 6, 11.0));
        g.addEdge(new WeightedEdge<>(3, 6, 9.0));
        g.addEdge(new WeightedEdge<>(4, 5, 4.0));
        g.addEdge(new WeightedEdge<>(4, 6, 20.0));
        g.addEdge(new WeightedEdge<>(4, 7, 5.0));
        g.addEdge(new WeightedEdge<>(5, 2, 1.0));
        g.addEdge(new WeightedEdge<>(5, 6, 13.0));
        g.addEdge(new WeightedEdge<>(7, 5, 6.0));
        g.addEdge(new WeightedEdge<>(7, 2, 7.0));
        return g;
    }

    @Test
    void dijkstra_spt_matches_scala_spec() {
        WeightedGraph<Integer, Double> g = buildDijkstraGraph();
        Map<Integer, WeightedEdge<Integer, Double>> spt = ShortestPaths.dijkstra(g, 0);

        assertFalse(spt.containsKey(0));

        assertSptEdge(spt, 1, 0, 1, 5.0);
        assertSptEdge(spt, 2, 5, 2, 1.0);
        assertSptEdge(spt, 3, 2, 3, 3.0);
        assertSptEdge(spt, 4, 0, 4, 9.0);
        assertSptEdge(spt, 5, 4, 5, 4.0);
        assertSptEdge(spt, 6, 2, 6, 11.0);
        assertSptEdge(spt, 7, 0, 7, 8.0);
    }

    @Test
    void dijkstra_all_vertices_reachable() {
        WeightedGraph<Integer, Double> g = buildDijkstraGraph();
        Map<Integer, WeightedEdge<Integer, Double>> spt = ShortestPaths.dijkstra(g, 0);
        for (int v = 1; v <= 7; v++)
            assertTrue(spt.containsKey(v), "vertex " + v + " missing from SPT");
    }

    @Test
    void dijkstra_undirected_throws() {
        WeightedGraph<Integer, Double> g = WeightedGraph.undirectedWeighted();
        g.addEdge(new WeightedEdge<>(0, 1, 1.0));
        assertThrows(IllegalStateException.class, () -> ShortestPaths.dijkstra(g, 0));
    }

    @Test
    void dijkstra_option3_matches_option1() {
        WeightedGraph<Integer, Double> g = buildDijkstraGraph();

        Map<Integer, WeightedEdge<Integer, Double>> spt1 = ShortestPaths.dijkstra(g, 0);
        Map<Integer, WeightedEdge<Integer, Double>> spt3 = ShortestPaths.dijkstra(
                g, 0,
                Double::sum,
                0.0,
                Double::compare);

        for (int v = 1; v <= 7; v++) {
            assertEquals(spt1.get(v).from(), spt3.get(v).from(), "from mismatch at " + v);
            assertEquals(spt1.get(v).to(), spt3.get(v).to(), "to mismatch at " + v);
            assertEquals(spt1.get(v).attribute(), spt3.get(v).attribute(), "weight mismatch at " + v);
        }
    }

    // -------------------------------------------------------------------------
    // A* — issue #206
    //
    // AStarSpec.scala makes these claims against the Scala API, so what is new here is the
    // façade itself: the defaulting of Random, the undirected guard, and the marshalling of
    // Function<V, Double> (and, for the custom form, BinaryOperator and Comparator) into what
    // the Scala side expects. The fixtures are deliberately the same ones, so that a
    // disagreement between the two sides is a façade bug and nothing else.
    // -------------------------------------------------------------------------

    @Test
    void aStar_finds_the_same_cost_as_dijkstra() {
        WeightedGraph<Integer, Double> g = buildGrid();

        Map<Integer, WeightedEdge<Integer, Double>> viaDijkstra = ShortestPaths.dijkstra(g, START);
        Map<Integer, WeightedEdge<Integer, Double>> viaAStar =
                ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan);

        assertEquals(costTo(viaDijkstra, GOAL), costTo(viaAStar, GOAL), 1e-9);
    }

    /**
     * The reason to use A* at all. Both searches stop at the same goal, so the heuristic is the
     * only difference between them — comparing against dijkstra would prove nothing, since
     * dijkstra has no goal and settles everything.
     */
    @Test
    void aStar_settles_fewer_vertices_than_the_same_search_with_no_heuristic() {
        WeightedGraph<Integer, Double> g = buildGrid();

        Map<Integer, WeightedEdge<Integer, Double>> guided =
                ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(42));
        Map<Integer, WeightedEdge<Integer, Double>> unguided =
                ShortestPaths.aStar(g, START, GOAL, v -> 0.0, new Random(42));

        assertTrue(guided.size() < unguided.size(),
                "settled: Manhattan " + guided.size() + ", zero-heuristic " + unguided.size());
        assertEquals(costTo(unguided, GOAL), costTo(guided, GOAL), 1e-9);
    }

    @Test
    void aStar_reconstructs_a_connected_path_from_start_to_goal() {
        WeightedGraph<Integer, Double> g = buildGrid();
        List<Integer> path = pathTo(ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan), GOAL);

        assertEquals(START, path.get(0));
        assertEquals(GOAL, path.get(path.size() - 1));
        for (int i = 1; i < path.size(); i++) {
            int u = path.get(i - 1);
            int v = path.get(i);
            assertEquals(1, Math.abs(row(u) - row(v)) + Math.abs(col(u) - col(v)),
                    "not a grid step: " + u + " -> " + v);
        }
    }

    @Test
    void aStar_stops_immediately_when_the_goal_is_the_start() {
        WeightedGraph<Integer, Double> g = buildGrid();
        Map<Integer, WeightedEdge<Integer, Double>> spt =
                ShortestPaths.aStar(g, START, START, ShortestPathsTest::manhattan);

        assertFalse(spt.containsKey(START), "the start vertex is never in the tree");
        assertEquals(0.0, costTo(spt, START), 1e-9);
    }

    @Test
    void aStar_undirected_throws() {
        WeightedGraph<Integer, Double> g = WeightedGraph.undirectedWeighted();
        g.addEdge(new WeightedEdge<>(0, 1, 1.0));
        assertThrows(IllegalStateException.class,
                () -> ShortestPaths.aStar(g, 0, 1, v -> 0.0));
    }

    @Test
    void aStar_is_optimal_on_the_tricky_graph_with_a_consistent_heuristic() {
        WeightedGraph<Integer, Double> g = buildTrickyGraph();
        assertEquals(3.0, costTo(ShortestPaths.aStar(g, 0, 3, v -> 0.0), 3), 1e-9);
    }

    /**
     * Asserting the wrong answer on purpose, as AStarSpec does. The Javadoc on aStar says an
     * inconsistent heuristic returns a suboptimal path and throws nothing; a warning no test
     * exercises quietly stops being true. 3.5 is the shortcut 0 -> 2 -> 3.
     *
     * <p>h(1) = 2.0 is admissible but inconsistent: h(1) &lt;= cost(1, 2) + h(2) would need
     * 2.0 &lt;= 1.0. Vertex 2 is settled early at 2.5 and never re-opened when 1 offers 2.0.</p>
     */
    @Test
    void aStar_returns_a_suboptimal_path_for_an_inconsistent_heuristic_and_throws_nothing() {
        WeightedGraph<Integer, Double> g = buildTrickyGraph();
        Map<Integer, WeightedEdge<Integer, Double>> spt =
                ShortestPaths.aStar(g, 0, 3, v -> v == 1 ? 2.0 : 0.0);

        assertEquals(3.5, costTo(spt, 3), 1e-9);
    }

    /**
     * The custom-attribute overload at E = Double must agree edge for edge with the Double one,
     * given the same generator. This is the only test that reaches combine, zero and comparator.
     */
    @Test
    void aStar_custom_attribute_form_matches_the_double_form() {
        WeightedGraph<Integer, Double> g = buildGrid();

        Map<Integer, WeightedEdge<Integer, Double>> viaDouble =
                ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(42));
        Map<Integer, WeightedEdge<Integer, Double>> viaCustom =
                ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan,
                        Double::sum, 0.0, Double::compare, new Random(42));

        assertEquals(viaDouble.keySet(), viaCustom.keySet(), "different regions settled");
        for (Integer v : viaDouble.keySet()) {
            assertEquals(viaDouble.get(v).from(), viaCustom.get(v).from(), "from mismatch at " + v);
            assertEquals(viaDouble.get(v).to(), viaCustom.get(v).to(), "to mismatch at " + v);
            assertEquals(viaDouble.get(v).attribute(), viaCustom.get(v).attribute(),
                    "weight mismatch at " + v);
        }
    }

    /**
     * The cost is a property of the graph; which equal-cost path is reported is not, and a seed
     * is what pins it. Both halves matter, and only the second needs the generator to reach the
     * Scala side intact — which is the façade's job here.
     */
    @Test
    void aStar_gives_one_cost_over_many_seeds_and_repeats_itself_for_one_seed() {
        WeightedGraph<Integer, Double> g = buildGrid();

        double first = costTo(ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(0)), GOAL);
        for (int seed = 1; seed < 20; seed++)
            assertEquals(first,
                    costTo(ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(seed)), GOAL),
                    1e-9, "cost varied at seed " + seed);

        assertEquals(pathTo(ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(7)), GOAL),
                pathTo(ShortestPaths.aStar(g, START, GOAL, ShortestPathsTest::manhattan, new Random(7)), GOAL));
    }

    // -------------------------------------------------------------------------
    // Helpers
    // -------------------------------------------------------------------------

    // -------------------------------------------------------------------------
    // dijkstraUntil — issue #249
    //
    // DijkstraUntilSpec.scala makes the claims against the Scala API. What is new here is the
    // façade: the defaulting of Random, the undirected guard, and the marshalling of the custom
    // form. The grid is the one the A* tests use.
    // -------------------------------------------------------------------------

    @Test
    void dijkstraUntil_finds_the_same_cost_as_dijkstra() {
        WeightedGraph<Integer, Double> g = buildGrid();
        Map<Integer, WeightedEdge<Integer, Double>> full = ShortestPaths.dijkstra(g, START);
        for (int goal : new int[]{vertex(0, 1), vertex(3, 4), vertex(6, 8), GOAL})
            assertEquals(costTo(full, goal), costTo(ShortestPaths.dijkstraUntil(g, START, v -> v == goal), goal), 1e-9,
                    "cost mismatch at " + goal);
    }

    @Test
    void dijkstraUntil_settles_fewer_vertices_than_dijkstra_for_a_near_goal() {
        WeightedGraph<Integer, Double> g = buildGrid();
        int near = vertex(1, 1);
        Map<Integer, WeightedEdge<Integer, Double>> partial = ShortestPaths.dijkstraUntil(g, START, v -> v == near);
        assertTrue(partial.containsKey(near));
        assertTrue(partial.size() < ShortestPaths.dijkstra(g, START).size(),
                "settled " + partial.size() + " vertices for a goal two steps away");
    }

    @Test
    void dijkstraUntil_stops_immediately_when_the_goal_is_the_start() {
        WeightedGraph<Integer, Double> g = buildGrid();
        assertTrue(ShortestPaths.dijkstraUntil(g, START, v -> v == START).isEmpty());
    }

    /**
     * The predicate's own use: the nearest of several targets. The far corner and a cell two
     * steps from the start both satisfy it, and the search must stop at the near one.
     */
    @Test
    void dijkstraUntil_stops_at_the_nearest_of_several_targets() {
        WeightedGraph<Integer, Double> g = buildGrid();
        int near = vertex(1, 1);
        Map<Integer, WeightedEdge<Integer, Double>> partial =
                ShortestPaths.dijkstraUntil(g, START, v -> v == near || v == GOAL);
        assertTrue(partial.containsKey(near));
        assertFalse(partial.containsKey(GOAL));
        assertEquals(2.0, costTo(partial, near), 1e-9);
    }

    @Test
    void dijkstraUntil_undirected_throws() {
        WeightedGraph<Integer, Double> g = WeightedGraph.undirectedWeighted();
        g.addEdge(new WeightedEdge<>(0, 1, 1.0));
        assertThrows(IllegalStateException.class, () -> ShortestPaths.dijkstraUntil(g, 0, v -> v == 1));
    }

    /**
     * The only test that reaches combine, zero and comparator on this path. With the same
     * generator, the two forms must settle the same region and record the same edges.
     */
    @Test
    void dijkstraUntil_custom_attribute_form_matches_the_double_form() {
        WeightedGraph<Integer, Double> g = buildGrid();
        int goal = vertex(6, 8);

        Map<Integer, WeightedEdge<Integer, Double>> viaDouble =
                ShortestPaths.dijkstraUntil(g, START, v -> v == goal, new Random(42));
        Map<Integer, WeightedEdge<Integer, Double>> viaCustom =
                ShortestPaths.dijkstraUntil(g, START, v -> v == goal, Double::sum, 0.0, Double::compare, new Random(42));

        assertEquals(viaDouble.keySet(), viaCustom.keySet(), "different regions settled");
        for (Integer v : viaDouble.keySet()) {
            assertEquals(viaDouble.get(v).from(), viaCustom.get(v).from(), "from mismatch at " + v);
            assertEquals(viaDouble.get(v).attribute(), viaCustom.get(v).attribute(),
                    "weight mismatch at " + v);
        }
    }

    private static void assertSptEdge(
            Map<Integer, WeightedEdge<Integer, Double>> spt,
            int vertex, int expectedFrom, int expectedTo, double expectedWeight) {
        assertTrue(spt.containsKey(vertex), "SPT missing vertex " + vertex);
        WeightedEdge<Integer, Double> e = spt.get(vertex);
        assertEquals(expectedFrom, e.from(), "wrong from at vertex " + vertex);
        assertEquals(expectedTo, e.to(), "wrong to at vertex " + vertex);
        assertEquals(expectedWeight, e.attribute(), "wrong weight at vertex " + vertex);
    }

    // The 12x12 grid with an expensive wall, as in AStarSpec.scala.

    private static final int N = 12;
    private static final int START = vertex(0, 0);
    private static final int GOAL = vertex(N - 1, N - 1);

    private static int vertex(int r, int c) {
        return r * N + c;
    }

    private static int row(int v) {
        return v / N;
    }

    private static int col(int v) {
        return v % N;
    }

    /** Column 5 is costly to enter, except at the last two rows, which leave a gap to go round by. */
    private static double enterCost(int v) {
        return col(v) == 5 && row(v) <= 9 ? 10.0 : 1.0;
    }

    private static WeightedGraph<Integer, Double> buildGrid() {
        WeightedGraph<Integer, Double> g = WeightedGraph.directedWeighted();
        int[][] steps = {{0, 1}, {1, 0}, {0, -1}, {-1, 0}};
        for (int r = 0; r < N; r++)
            for (int c = 0; c < N; c++)
                for (int[] step : steps) {
                    int nr = r + step[0];
                    int nc = c + step[1];
                    if (nr >= 0 && nr < N && nc >= 0 && nc < N)
                        g.addEdge(new WeightedEdge<>(vertex(r, c), vertex(nr, nc), enterCost(vertex(nr, nc))));
                }
        return g;
    }

    /**
     * Manhattan distance to GOAL. Consistent, because every edge costs at least 1 and one step
     * changes the distance by at most 1.
     */
    private static double manhattan(int v) {
        return Math.abs(row(v) - row(GOAL)) + Math.abs(col(v) - col(GOAL));
    }

    /**
     * Four vertices on which an admissible but inconsistent heuristic makes A* answer 3.5 where
     * the true shortest path 0 -> 1 -> 2 -> 3 costs 3.0. The 2.5 arc is the tempting shortcut.
     */
    private static WeightedGraph<Integer, Double> buildTrickyGraph() {
        WeightedGraph<Integer, Double> g = WeightedGraph.directedWeighted();
        g.addEdge(new WeightedEdge<>(0, 1, 1.0));
        g.addEdge(new WeightedEdge<>(1, 2, 1.0));
        g.addEdge(new WeightedEdge<>(2, 3, 1.0));
        g.addEdge(new WeightedEdge<>(0, 2, 2.5));
        return g;
    }

    /** Sums the edges from target back to the root of the tree; 0.0 if target is not in it. */
    private static double costTo(Map<Integer, WeightedEdge<Integer, Double>> spt, int target) {
        double total = 0.0;
        for (int v = target; spt.containsKey(v); ) {
            WeightedEdge<Integer, Double> e = spt.get(v);
            total += e.attribute();
            v = e.from();
        }
        return total;
    }

    /** The vertices from the root of the tree down to target, target last. */
    private static List<Integer> pathTo(Map<Integer, WeightedEdge<Integer, Double>> spt, int target) {
        LinkedList<Integer> path = new LinkedList<>();
        path.addFirst(target);
        for (int v = target; spt.containsKey(v); ) {
            v = spt.get(v).from();
            path.addFirst(v);
        }
        return path;
    }
}