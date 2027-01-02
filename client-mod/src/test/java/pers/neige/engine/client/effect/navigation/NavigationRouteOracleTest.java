package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import java.util.ArrayDeque;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Block;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationRouteOracleTest {
    // Keep the acceptance limit independent of the production search bound.
    private static final int WALK_LIMIT = 160;
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Cell GOAL = new Cell(4, 1, 0);

    // Each character describes a column. A low ceiling (^) permits walking but prevents stepping up under it.
    private record Grid(@NonNull String... rows) implements Terrain {
        @Override
        public @NonNull Block at(int x, int y, int z) {
            if (z < 0 || z >= rows.length || x < 0 || x >= rows[z].length()) return BLOCKED;
            char tile = rows[z].charAt(x);
            if (tile == '#' || tile == '^' && y == 3 || tile == '!' && y == 2) return BLOCKED;
            if (tile == 'U' || tile == '?' && y == 1) return UNKNOWN;
            if (tile == 'o') return OPEN;
            int floor = switch (tile) {
                case '1', '2' -> tile - '0';
                case 'v' -> -1;
                case 'p' -> -2;
                default -> 0;
            };
            return y <= floor ? FLOOR : OPEN;
        }

        // Enumerate every possible landing independently of the start and the engine's step ordering.
        @NonNull Set<Cell> landings() {
            val cells = new HashSet<Cell>();
            for (int z = 0; z < rows.length; z++) {
                for (int x = 0; x < rows[z].length(); x++) {
                    for (int y = -1; y <= 3; y++) {
                        if (at(x, y - 1, z) == FLOOR && at(x, y, z) == OPEN && at(x, y + 1, z) == OPEN) {
                            cells.add(new Cell(x, y, z));
                        }
                    }
                }
            }
            return cells;
        }

        boolean connects(@NonNull Cell a, @NonNull Cell b) {
            if (Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()) != 1 || Math.abs(a.y() - b.y()) > 1) return false;
            // Sweep the player's full height across both columns at the higher foot level.
            int head = Math.max(a.y(), b.y()) + 1;
            return at(a.x(), head, a.z()) == OPEN && at(b.x(), head, b.z()) == OPEN;
        }
    }

    private static int shortest(@NonNull Grid grid, @NonNull Set<Cell> landings, @NonNull Cell from, @NonNull Cell to) {
        if (!landings.contains(from) || !landings.contains(to)) return -1;
        val queue = new ArrayDeque<Cell>();
        val seen = new HashSet<Cell>();
        queue.add(from);
        seen.add(from);
        for (int steps = 0; !queue.isEmpty(); steps++) {
            for (int left = queue.size(); left > 0; left--) {
                val cell = queue.remove();
                if (cell.equals(to)) return steps;
                for (val other : landings) {
                    if (grid.connects(cell, other) && seen.add(other)) queue.add(other);
                }
            }
        }
        return -1;
    }

    private static int check(@NonNull NavigationRoute route, @NonNull Grid grid, @NonNull Cell from, @NonNull Cell to) {
        val cells = grid.landings();
        int steps = shortest(grid, cells, from, to);
        val map = String.join("/", grid.rows());
        if (steps < 0 || steps > WALK_LIMIT) {
            assertEquals("unreachable", route.status, map);
            assertTrue(route.points.isEmpty(), map);
        } else {
            assertEquals("active", route.status, map);
            assertEquals(Reason.NONE, route.reason, map);
            assertEquals(steps + 1, route.points.size(), map);
            assertEquals(from, route.points.getFirst(), map);
            assertEquals(to, route.points.getLast(), map);
            assertTrue(cells.containsAll(route.points), map);
            for (int i = 1; i < route.points.size(); i++) {
                assertTrue(grid.connects(route.points.get(i - 1), route.points.get(i)), map + " step " + i);
            }
        }
        return steps;
    }

    private static int solve(@NonNull Grid grid, @NonNull Cell from, @NonNull Cell to) {
        val route = new NavigationRoute();
        route.update(from, to, Math.hypot(to.x() - from.x(), to.z() - from.z()), 0.25, grid);
        return check(route, grid, from, to);
    }

    @Test
    void stairsRequireSupportAndClearanceOnBothSides() {
        for (val row : new String[]{".....", ".121.", ".v.v.", ".^.^."}) {
            assertEquals(4, solve(new Grid(row), START, GOAL), row);
        }
        for (val row : new String[]{".^1..", "..1^.", "..!..", "..2..", "..p..", "..o..", "..#.."}) {
            val grid = new Grid(row);
            assertEquals(-1, solve(grid, START, GOAL), row);
            assertEquals(-1, solve(grid, GOAL, START), row);
        }
    }

    @Test
    void acceptsEitherShortestDetourAndBacktracksFromDeadEnds() {
        val fork = new Grid(".....", "..#..", ".....");
        assertEquals(6, solve(fork, new Cell(0, 1, 1), new Cell(4, 1, 1)));
        val deadEnd = new Grid("....#..", ".#####.", ".......");
        assertEquals(10, solve(deadEnd, START, new Cell(6, 1, 0)));
        // All 128 wall layouts with the opposite corners kept clear, including diagonal-only gaps.
        for (int mask = 0; mask < 128; mask++) {
            val tiles = ".........".toCharArray();
            for (int i = 0; i < 7; i++) if ((mask & 1 << i) != 0) tiles[i + 1] = '#';
            solve(new Grid(new String(tiles, 0, 3), new String(tiles, 3, 3), new String(tiles, 6, 3)),
                START, new Cell(2, 1, 2));
        }
    }

    @Test
    void aBlockedSecondLegKeepsExitsOnBothSidesOfTheCorner() {
        val goal = new Cell(4, 1, 4);
        val before = new Grid(".....", ".###.", ".###.", ".####", ".....");
        val after = new Grid(".....", "####.", "###..", "###.#", "###..");
        val route = new NavigationRoute();
        route.update(START, goal, 5.66, 1, before);
        assertEquals(8, check(route, before, START, goal));
        val original = route.points;
        for (int tick = 0; tick < 5; tick++) route.update(START, goal, 5.66, 1, after);
        assertEquals(10, check(route, after, START, goal));
        assertEquals(new Cell(0, 1, 1), original.get(1));
        assertEquals(1, route.replans);
    }

    private static void straight(@NonNull Grid grid, @NonNull Cell end, int length) {
        for (val from : new Cell[]{START, end}) {
            val to = from.equals(START) ? end : START;
            val route = new NavigationRoute();
            route.update(from, to, length, 0.25, (x, y, z) -> {
                assertTrue(length <= WALK_LIMIT, "out-of-range search must not inspect terrain");
                return grid.at(x, y, z);
            });
            assertEquals(length, check(route, grid, from, to));
            if (length > WALK_LIMIT) {
                assertEquals(Reason.TOO_FAR, route.reason);
                assertEquals(0, route.visits);
            } else {
                assertEquals(length + 1, route.visits);
            }
        }
    }

    @Test
    void boundsActualWalkingStepsIncludingDetours() {
        for (int length : new int[]{63, 64, 65, 160, 161}) {
            straight(new Grid(".".repeat(length + 1)), new Cell(length, 1, 0), length);
            val column = new String[length + 1];
            Arrays.fill(column, ".");
            straight(new Grid(column), new Cell(0, 1, length), length);

            // Only the far end connects the two legs. The goal is just two or three blocks away by Manhattan distance.
            val leg = ".".repeat((length + 1) / 2);
            val folded = new Grid(leg, "#".repeat(leg.length() - 1) + ".", leg);
            val goal = new Cell(length % 2, 1, 2);
            val route = new NavigationRoute();
            route.update(START, goal, Math.hypot(goal.x(), goal.z()), 0.25, folded);
            assertEquals(length, check(route, folded, START, goal));
            if (length > WALK_LIMIT) {
                assertEquals(Reason.BUDGET, route.reason);
                assertTrue(route.visits > 0 && route.visits < 384);
            }
        }
        for (int length : new int[]{62, 63, 158, 159}) {
            val route = new NavigationRoute();
            val goal = new Cell(length, 1, 0);
            val detour = new Grid(".#" + ".".repeat(length - 1), ".".repeat(length + 1));
            route.update(START, goal, length, 0.25, detour);
            assertEquals(length + 2, check(route, detour, START, goal));
            if (length + 2 > WALK_LIMIT) assertEquals(Reason.BUDGET, route.reason);
        }
    }

    @Test
    void losingAMiddleOrTargetChunkWithdrawsTheRouteAndRetriesWithoutANewCommand() {
        for (int length : new int[]{65, 160}) {
            val loaded = new Grid(".".repeat(length + 1));
            val goal = new Cell(length, 1, 0);
            val route = new NavigationRoute();
            route.update(START, goal, length, 0.25, loaded);
            assertEquals(length, check(route, loaded, START, goal));
            for (int first : new int[]{32, length / 16 * 16}) {
                int end = Math.min(first + 16, length + 1);
                val missing = new Grid(".".repeat(first) + "U".repeat(end - first) + ".".repeat(length + 1 - end));
                int previous = route.replans;
                for (int tick = 0; tick < 75 && previous == route.replans; tick++) {
                    route.update(START, goal, length, 0.25, missing);
                }
                assertEquals(previous + 1, route.replans);
                assertEquals(Reason.UNKNOWN, route.reason);
                assertEquals(-1, check(route, missing, START, goal));
                if (end > length) assertEquals(0, route.visits);
                else assertTrue(route.visits > 0 && route.visits < 384);
                for (int tick = 0; tick < 19; tick++) {
                    route.update(START, goal, length, 0.25, (x, y, z) -> fail("early retry"));
                }
                route.update(START, goal, length, 0.25, loaded);
                assertEquals(previous + 2, route.replans);
                assertEquals(length, check(route, loaded, START, goal));
            }
        }
    }

    @Test
    void shorterApproachesToTheSameLandingDoNotUseUpTheBudget() {
        val rows = new String[13];
        for (int z = 0; z < rows.length; z++) {
            val row = ".".repeat(31).toCharArray();
            if (z >= 3 && z <= 9) row[5] = '#';
            if (z >= 1 && z <= 11) row[27] = '#';
            rows[z] = new String(row);
        }
        val grid = new Grid(rows);
        val start = new Cell(2, 1, 6);
        val goal = new Cell(29, 1, 6);
        val route = new NavigationRoute();
        route.update(start, goal, 27, 0.25, grid);
        assertEquals(39, check(route, grid, start, goal));
        assertTrue(route.visits <= 384);
    }

    @Test
    void aLevelDetourCanTurnBeforeTheWallWithoutAddingSteps() {
        val grid = new Grid(".....", "..#..", "..#..", "..#..", ".....");
        val start = new Cell(0, 1, 2);
        val goal = new Cell(4, 1, 2);
        val route = new NavigationRoute();
        route.update(start, goal, 4, 0.25, grid);
        assertEquals(8, check(route, grid, start, goal));
        int turns = 0;
        for (int i = 2; i < route.points.size(); i++) {
            val a = route.points.get(i - 2);
            val b = route.points.get(i);
            if (a.x() != b.x() && a.z() != b.z()) turns++;
        }
        assertEquals(2, turns);
    }

    @Test
    void removingATurnMustNotAddAClimbEarlierOnTheRoute() {
        val grid = new Grid(".....", "..#..", "..#..", "1.#..", ".....");
        val start = new Cell(0, 1, 2);
        val goal = new Cell(4, 1, 2);
        val route = new NavigationRoute();
        route.update(start, goal, 4, 0.25, grid);
        assertEquals(8, check(route, grid, start, goal));
        assertTrue(route.points.stream().allMatch(point -> point.y() == 1));
    }

    @Test
    void theGoalItselfMustFitTheDequeueBudget() {
        val rows = new String[19];
        Arrays.fill(rows, ".".repeat(27) + "#....");
        rows[0] = rows[18] = ".".repeat(32);
        val grid = new Grid(rows);
        val start = new Cell(9, 1, 9);
        // Both goals have 18 * 17 + 8 * 8 = 370 cells with lower f. Either end of the wall gives
        // the same decreasing h sequence, including the goal, regardless of queue order among ties.
        val near = new Cell(30, 1, 9);
        val exact = new NavigationRoute();
        exact.update(start, near, 21, 0.25, grid);
        assertEquals(39, check(exact, grid, start, near));
        assertEquals(384, exact.visits); // 370 + 14

        val far = new Cell(31, 1, 9);
        assertEquals(40, shortest(grid, grid.landings(), start, far));
        val over = new NavigationRoute();
        over.update(start, far, 22, 0.25, grid);
        assertEquals(384, over.visits); // 370 + 15 would require one more dequeue after enqueueing the goal.
        assertEquals("unreachable", over.status);
        assertEquals(Reason.BUDGET, over.reason);
        assertTrue(over.points.isEmpty());
    }

    @Test
    void distinguishesUnloadedTerrainFromASealedRouteAndAVisitLimit() {
        val unknown = new Grid("..?..");
        val route = new NavigationRoute();
        route.update(START, GOAL, 4, 0.25, unknown);
        assertEquals(-1, check(route, unknown, START, GOAL));
        assertEquals(Reason.UNKNOWN, route.reason);
        val sealed = new Grid("..#..");
        for (int tick = 0; tick < 20; tick++) route.update(START, GOAL, 4, 0.25, sealed);
        assertEquals(-1, check(route, sealed, START, GOAL));
        assertEquals(Reason.NO_PATH, route.reason);
        val bypass = new Grid("..?..", ".....");
        for (int tick = 0; tick < 20; tick++) route.update(START, GOAL, 4, 0.25, bypass);
        assertEquals(6, check(route, bypass, START, GOAL));
        for (val barrier : new Block[]{BLOCKED, UNKNOWN}) {
            val bounded = new NavigationRoute();
            bounded.update(START, GOAL, 4, 0.25, (x, y, z) -> x == 2 ? barrier : y <= 0 ? FLOOR : OPEN);
            assertEquals(384, bounded.visits);
            assertEquals("unreachable", bounded.status);
            assertTrue(bounded.points.isEmpty());
            assertEquals(barrier == UNKNOWN ? Reason.UNKNOWN : Reason.BUDGET, bounded.reason);
            bounded.update(GOAL, GOAL, 0, 0.25, sealed);
            assertEquals("arrived", bounded.status);
            assertEquals(Reason.NONE, bounded.reason);
        }
    }

    @Test
    void rechecksCurrentSupportBeforeReusingTheRemainingRoute() {
        val route = new NavigationRoute();
        val flat = new Grid(".....");
        route.update(START, GOAL, 4, 0.25, flat);
        assertEquals(4, check(route, flat, START, GOAL));
        val moved = new Cell(1, 1, 0);
        val collapsed = new Grid(".o...");
        for (int tick = 0; tick < 5; tick++) route.update(moved, GOAL, 3, 0.25, collapsed);
        assertEquals(-1, check(route, collapsed, moved, GOAL));
        assertEquals(1, route.replans);
        for (int tick = 0; tick < 20; tick++) route.update(moved, GOAL, 3, 0.25, flat);
        assertEquals(3, check(route, flat, moved, GOAL));
        assertEquals(2, route.replans);
        route.update(GOAL, GOAL, 0.25, 0.25, (x, y, z) -> fail("arrival must not inspect terrain"));
        assertEquals("arrived", route.status);
        assertTrue(route.points.isEmpty());
    }
}
