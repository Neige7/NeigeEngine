package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import java.util.HashSet;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationSearchTest {
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Terrain FLAT = (x, y, z) -> y <= 0 ? FLOOR : OPEN;

    private static void checkReads(int distance, int steps, int limit, @NonNull Terrain terrain) {
        val route = new NavigationRoute();
        val goal = new Cell(distance, 1, 0);
        int[] reads = {0};
        route.update(START, goal, distance, 1, (x, y, z) -> {
            reads[0]++;
            return terrain.at(x, y, z);
        });
        assertEquals(steps + 1, route.points.size());
        assertEquals(goal, route.points.getLast());
        assertTrue(reads[0] > 0 && reads[0] <= limit, "terrain reads: " + reads[0]);
    }

    @Test
    void revisitingNeighborsUsesFewerWorldQueries() {
        // The original searches read 54, 774, 76 and 40 blocks respectively.
        checkReads(4, 4, 36, FLAT);
        checkReads(64, 64, 576, FLAT);
        checkReads(4, 6, 52, (x, y, z) -> x == 2 && z == 0 && y <= 2 ? FLOOR : FLAT.at(x, y, z));
        checkReads(4, 4, 24, (x, y, z) -> z != 0 || x < 0 || x > 4 ? BLOCKED :
            y <= (x == 1 ? 1 : 0) ? FLOOR : OPEN);
        checkReads(65, 65, 585, FLAT);
        checkReads(160, 160, 1440, FLAT);
    }

    @Test
    void openCornersOnlyReadTheColumnsOnTheRoute() {
        for (int x : new int[]{-96, 96}) {
            for (int z : new int[]{-64, 64}) {
                val route = new NavigationRoute();
                val goal = new Cell(x, 1, z);
                val reads = new HashSet<Cell>();
                route.update(START, goal, Math.hypot(x, z), 1, (a, y, b) -> {
                    assertTrue(reads.add(new Cell(a, y, b)), "duplicate terrain read");
                    return FLAT.at(a, y, b);
                });
                assertEquals(161, route.visits);
                assertEquals(161, route.points.size());
                assertEquals(goal, route.points.getLast());
                assertEquals(3 * route.points.size(), reads.size());
                for (val point : route.points) {
                    for (int y = 0; y <= 2; y++) assertTrue(reads.contains(new Cell(point.x(), y, point.z())));
                }
            }
        }
    }

    @Test
    void onlyAdjacentLevelGoalsCanSkipFurtherProbesAndStillRequireADequeue() {
        val route = new NavigationRoute();
        val next = new Cell(1, 1, 0);
        int[] reads = {0};
        route.update(START, next, 1, 0.25, (x, y, z) -> {
            reads[0]++;
            return FLAT.at(x, y, z);
        });
        assertEquals(6, reads[0]);
        assertEquals(2, route.visits);
        assertEquals(next, route.points.getLast());

        val stairs = new NavigationRoute();
        val raised = new Cell(1, 2, 0);
        Terrain ceiling = (x, y, z) -> z != 0 || x < 0 || x > 1 || x == 0 && y == 3 ? BLOCKED :
            y <= x ? FLOOR : OPEN;
        stairs.update(START, raised, 1.41, 0.25, ceiling);
        assertTrue(stairs.points.isEmpty());
        assertEquals(Reason.NO_PATH, stairs.reason);
    }

    @Test
    void retriesWithFreshTerrainAcrossTheCoordinateOrigin() {
        val route = new NavigationRoute();
        val start = new Cell(-2, 0, -2);
        val goal = new Cell(2, 0, 2);
        Terrain ground = (x, y, z) -> y < 0 ? FLOOR : OPEN;
        route.update(start, goal, 5.66, 1, (x, y, z) -> x == 2 && z == 2 && y == 0 ? BLOCKED : ground.at(x, y, z));
        assertTrue(route.points.isEmpty());
        for (int i = 0; i < 20; i++) route.update(start, goal, 5.66, 1, ground);
        assertEquals(9, route.points.size());
    }

    @Test
    void reusingTheRouteChecksTheCurrentHeadroomOnSchedule() {
        val route = new NavigationRoute();
        val goal = new Cell(4, 1, 0);
        route.update(START, goal, 4, 1, FLAT);
        int visits = route.visits;
        assertTrue(visits > 0);
        Terrain idle = (x, y, z) -> fail("unexpected terrain query while waiting");
        for (int i = 0; i < 4; i++) route.update(START, goal, 4, 1, idle);
        assertEquals(visits, route.visits);
        route.update(START, goal, 4, 1, (x, y, z) -> x == 0 && y == 2 && z == 0 ? BLOCKED : FLAT.at(x, y, z));
        assertEquals(Reason.NO_PATH, route.reason);
        assertEquals(0, route.visits);
        assertEquals(1, route.replans);
        assertTrue(route.points.isEmpty());
        for (int i = 0; i < 19; i++) route.update(START, goal, 4, 1, idle);
        route.update(START, goal, 4, 1, FLAT);
        assertEquals(Reason.NONE, route.reason);
        assertEquals(2, route.replans);
        assertEquals(5, route.points.size());
    }

    @Test
    void detectsAnObstructionAtTheFifthStepAndKeepsAValidDetour() {
        val route = new NavigationRoute();
        val goal = new Cell(8, 1, 0);
        route.update(START, goal, 8, 1, FLAT);
        Terrain wall = (x, y, z) -> x == 5 && z == 0 ? BLOCKED : FLAT.at(x, y, z);
        for (int i = 0; i < 5; i++) route.update(START, goal, 8, 1, wall);
        assertEquals(1, route.replans);
        assertEquals(11, route.points.size());
        assertFalse(route.points.contains(new Cell(5, 1, 0)));
        val detour = route.points;
        for (int i = 0; i < 10; i++) route.update(START, goal, 8, 1, FLAT);
        assertSame(detour, route.points);
        assertEquals(1, route.replans);
    }

    @Test
    void checksFarStepsInBoundedGroupsEvenAfterTrimmingTheRoute() {
        // Flat ground takes three reads per column, including the current position.
        checkFarSteps(64, 27, 15);
        checkFarSteps(65, 30, 13);
        checkFarSteps(160, 48, 15);
    }

    private static void checkFarSteps(int length, int readLimit, int rounds) {
        val route = new NavigationRoute();
        val goal = new Cell(length, 1, 0);
        route.update(START, goal, length, 1, FLAT);
        assertEquals(length + 1, route.points.size());
        int visits = route.visits;
        int[] reads = {0};
        Terrain missing = (x, y, z) -> {
            reads[0]++;
            return x == length ? UNKNOWN : FLAT.at(x, y, z);
        };
        for (int round = 0; round < rounds; round++) {
            reads[0] = 0;
            // Preserve the short-route case. Continuous walking must not shrink the scan until it falls behind.
            int walked = length == 64 ? Math.min(round, 1) * 2 : round * 2;
            val start = new Cell(walked, 1, 0);
            for (int i = 0; i < 5; i++) route.update(start, goal, goal.x() - start.x(), 1, missing);
            // Replanning reads the start again and stops at the first unknown block under the goal.
            boolean last = round == rounds - 1;
            assertTrue(reads[0] > 0 && reads[0] <= readLimit + (last ? 4 : 0));
            if (last) break;
            assertEquals(0, route.replans);
            assertEquals(visits, route.visits);
            assertEquals(start, route.points.getFirst());
        }
        assertEquals(1, route.replans);
        assertEquals(Reason.UNKNOWN, route.reason);
        assertTrue(route.points.isEmpty());
    }
}
