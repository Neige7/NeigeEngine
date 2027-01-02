package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationCorridorTest {
    private static final @NonNull Cell START = new Cell(-7, 1, -19);
    private static final @NonNull Terrain FLAT = (x, y, z) -> y <= 0 ? FLOOR : OPEN;

    private static void plan(@NonNull NavigationRoute route, @NonNull Cell start, @NonNull Cell goal,
                             @NonNull Terrain terrain) {
        for (int i = 0; i < 5; i++) route.update(start, goal, start.estimate(goal), 0.25, terrain);
        assertTrue(route.visits <= 384 && route.regions <= 48);
        assertEquals(start, route.points.getFirst());
        for (int i = 1; i < route.points.size(); i++) {
            val a = route.points.get(i - 1);
            val b = route.points.get(i);
            assertEquals(1, Math.abs(a.x() - b.x()) + Math.abs(a.z() - b.z()));
            assertTrue(Math.abs(a.y() - b.y()) <= 1);
            assertEquals(FLOOR, terrain.at(b.x(), b.y() - 1, b.z()));
            assertEquals(OPEN, terrain.at(b.x(), b.y(), b.z()));
            assertEquals(OPEN, terrain.at(b.x(), b.y() + 1, b.z()));
        }
    }

    @Test
    void refinesLoadedRoutesBeyondTheLocalLimitAndReroutesFailedCrossings() {
        val goal = new Cell(START.x() + 192, 1, START.z());
        for (int wall : new int[]{0, 1, 12}) {
            val route = new NavigationRoute(true);
            Terrain terrain = (x, y, z) -> x == START.x() + 39 && Math.abs(z - START.z()) < wall
                ? BLOCKED : FLAT.at(x, y, z);
            plan(route, START, goal, terrain);
            assertEquals("active", route.status);
            assertTrue(route.regions > 0);
            assertEquals(goal, route.points.getLast());
            if (wall == 0) assertEquals(193, route.points.size());
        }
    }

    @Test
    void skipsAnAnchorWhenBothLegsDetourThroughTheSameCell() {
        val route = new NavigationRoute(true);
        val goal = new Cell(START.x() + 192, 1, START.z());
        Terrain terrain = (x, y, z) -> z == START.z() && (x == START.x() + 1 || x == START.x() + 17)
            ? BLOCKED : FLAT.at(x, y, z);
        plan(route, START, goal, terrain);
        assertEquals("active", route.status);
        assertEquals(195, route.points.size());
        assertEquals(route.points.size(), route.points.stream().distinct().count());
    }

    @Test
    void connectsOffGridGoalsWithoutRetracingStepsOnOpenGround() {
        for (int x = 104; x < 136; x++) {
            for (int z = 65; z < 97; z++) {
                val goal = new Cell(START.x() + x, 1, START.z() + z);
                val route = new NavigationRoute(true);
                route.update(START, goal, x + z, 1, FLAT);
                assertEquals("active", route.status);
                assertEquals(x + z + 1, route.points.size());
                assertEquals(goal, route.points.getLast());
            }
        }
    }

    @Test
    void walksAcrossRollingWindowsAndOnlyArrivesAtTheRealGoal() {
        val route = new NavigationRoute(true);
        val goal = new Cell(START.x() - 1024, 1, START.z() + 96);
        var player = START;
        for (int window = 0; window < 60; window++) {
            val here = player;
            Terrain terrain = (x, y, z) -> Math.max(Math.abs(x - here.x()), Math.abs(z - here.z())) > 64
                ? UNKNOWN : FLAT.at(x, y, z);
            plan(route, here, goal, terrain);
            val end = route.points.getLast();
            if (end.equals(goal)) {
                assertEquals("active", route.status);
                route.update(goal, goal, 0, 0.25, terrain);
                assertEquals("arrived", route.status);
                assertTrue(route.points.isEmpty());
                assertTrue(route.replans > 10);
                return;
            }
            assertEquals("partial", route.status);
            assertTrue(end.estimate(goal) < here.estimate(goal));
            player = route.points.get(Math.max(1, route.points.size() - 9));
        }
        fail("the rolling route stopped advancing");
    }

    @Test
    void keepsTheVerifiedPrefixWhenFurtherRegionsOrCrossingsCannotBeResolved() {
        val goal = new Cell(START.x() + 1024, 1, START.z());
        for (int wall : new int[]{66, 80}) {
            val route = new NavigationRoute(true);
            Terrain terrain = (x, y, z) -> x == START.x() + wall ? BLOCKED : FLAT.at(x, y, z);
            plan(route, START, goal, terrain);
            assertEquals("partial", route.status);
            assertEquals(65, route.points.size());
            assertEquals(new Cell(START.x() + 64, 1, START.z()), route.points.getLast());
            for (int i = 0; i < 20; i++) route.update(START, goal, 1024, 1, FLAT);
            assertEquals(257, route.points.size());
        }
    }

    @Test
    void refreshesTheFrontierWithoutReusingOldTerrainOrChangingTheTarget() {
        val goal = new Cell(START.x() + 1024, 1, START.z());
        val route = new NavigationRoute(true);
        Terrain limited = (x, y, z) -> x > START.x() + 64 ? UNKNOWN : FLAT.at(x, y, z);
        plan(route, START, goal, limited);
        val old = route.points;
        assertEquals(65, old.size());
        assertEquals(old.getLast(), route.endpoint(goal));
        assertNull(route.endpoint(old.getLast()));
        plan(route, START, goal, limited);
        assertSame(old, route.points);
        plan(route, START, goal, FLAT);
        assertEquals(257, route.points.size());
        for (int i = 0; i < 40; i++) route.update(START, goal, 1024, 1, FLAT);
        assertEquals(1, route.replans);
        route.invalidate();
        plan(route, START, goal, limited);
        assertEquals(old, route.points);
        assertEquals(2, route.replans);
    }

    @Test
    void neverBridgesAMissingChunkOrASealedHazardAndDoesNotScanToTheDestination() {
        val goal = new Cell(29_000_000, 1, START.z());
        val route = new NavigationRoute(true);
        Terrain terrain = (x, y, z) -> {
            assertTrue(Math.abs(x - START.x()) <= 256);
            return x >= START.x() + 51 ? UNKNOWN : FLAT.at(x, y, z);
        };
        plan(route, START, goal, terrain);
        assertEquals("partial", route.status);
        assertTrue(route.points.getLast().x() < START.x() + 51);
        route.invalidate();
        route.update(START, goal, 29_000_007, 1, (x, y, z) ->
            x == START.x() + 1 && y == 0 ? HAZARD_FLOOR : FLAT.at(x, y, z));
        assertTrue(route.points.isEmpty());
        assertEquals("unreachable", route.status);
        assertTrue(route.visits <= 384 && route.regions <= 48);
    }
}
