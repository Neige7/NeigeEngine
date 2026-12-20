package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Block;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationRouteTest {
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Cell END = new Cell(4, 1, 0);
    private static final @NonNull Terrain FLAT = (x, y, z) -> y <= 0 ? FLOOR : OPEN;

    @Test
    void detoursWhenTheNextStepsBecomeBlocked() {
        val route = new NavigationRoute();
        route.update(START, END, 4, 1, FLAT);
        assertEquals(5, route.points.size());
        Terrain wall = (x, y, z) -> x == 2 && z == 0 && y <= 2 ? FLOOR : FLAT.at(x, y, z);
        for (int i = 0; i < 5; i++) route.update(START, END, 4, 1, wall);
        assertEquals("active", route.status);
        assertEquals(1, route.replans);
        assertEquals(7, route.points.size());
        assertFalse(route.points.contains(new Cell(2, 1, 0)));
        assertEquals(END, route.points.getLast());
    }

    @Test
    void trimsTravelledStepsAndReplansOnDeviationOrMovingTarget() {
        val route = new NavigationRoute();
        route.update(START, END, 4, 1, FLAT);
        for (int i = 0; i < 5; i++) route.update(new Cell(1, 1, 0), END, 3, 1, FLAT);
        assertEquals(0, route.replans);
        assertEquals(4, route.points.size());
        val offRoute = new Cell(1, 1, 3);
        for (int i = 0; i < 5; i++) route.update(offRoute, END, 4.24, 1, FLAT);
        assertEquals(1, route.replans);
        assertEquals(offRoute, route.points.getFirst());
        val moving = new Cell(5, 1, 1);
        for (int i = 0; i < 5; i++) route.update(offRoute, moving, 4.47, 1, FLAT);
        assertEquals(2, route.replans);
        assertEquals(moving, route.points.getLast());
        route.update(END, moving, 1.5, 1.5, FLAT);
        assertEquals("arrived", route.status);
        assertTrue(route.points.isEmpty());
    }

    @Test
    void stepsUpAndDownOnlyWithHeadroom() {
        Terrain step = (x, y, z) -> z != 0 || x < 0 || x > 4 ? BLOCKED : y <= (x == 1 ? 1 : 0) ? FLOOR : OPEN;
        val route = new NavigationRoute();
        route.update(START, END, 4, 1, step);
        assertEquals(new Cell(1, 2, 0), route.points.get(1));
        assertEquals(new Cell(2, 1, 0), route.points.get(2));
        Terrain ceiling = (x, y, z) -> x == 0 && y == 3 ? FLOOR : step.at(x, y, z);
        val blocked = new NavigationRoute();
        blocked.update(START, END, 4, 1, ceiling);
        assertEquals("unreachable", blocked.status);
        assertTrue(blocked.points.isEmpty());
    }

    @Test
    void doesNotCrossUnknownTerrainAndRetriesAfterLoading() {
        for (val barrier : new Block[]{BLOCKED, UNKNOWN}) {
            val route = new NavigationRoute();
            route.update(START, END, 4, 1, (x, y, z) -> x > 1 ? barrier : FLAT.at(x, y, z));
            assertEquals("unreachable", route.status);
            assertEquals(barrier == UNKNOWN ? Reason.UNKNOWN : Reason.NO_PATH, route.reason);
            assertEquals(0, route.visits);
            for (int i = 0; i < 20; i++) route.update(START, END, 4, 1, FLAT);
            assertEquals("active", route.status);
            assertEquals(Reason.NONE, route.reason);
            assertEquals(END, route.points.getLast());
            assertEquals(1, route.replans);
        }
        val far = new NavigationRoute();
        far.update(START, new Cell(0, 1, -200), 200, 1, (x, y, z) -> fail("unexpected chunk access"));
        assertEquals("unreachable", far.status);
        assertEquals(Reason.TOO_FAR, far.reason);
    }

    @Test
    void givesUpAtTheSearchBudgetInsteadOfScanningTheWholeWorld() {
        val route = new NavigationRoute();
        int[] reads = {0};
        route.update(START, END, 4, 1, (x, y, z) -> {
            reads[0]++;
            return x == 2 ? BLOCKED : FLAT.at(x, y, z);
        });
        assertEquals("unreachable", route.status);
        assertTrue(reads[0] <= 6 + 384 * 4 * 4);
    }
}
