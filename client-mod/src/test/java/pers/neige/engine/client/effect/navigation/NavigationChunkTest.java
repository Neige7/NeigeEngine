package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationChunkTest {
    private static final @NonNull Cell START = new Cell(-1, 1, 0);
    private static final @NonNull Cell GOAL = new Cell(64, 1, 0);
    private static final @NonNull Terrain HALL = (x, y, z) ->
        z != 0 || x < -1 || x > 64 ? BLOCKED : y <= 0 ? FLOOR : OPEN;

    @Test
    void losingTheLastChunkDropsTheWholePathAndRetriesWithoutANewCommand() {
        val route = new NavigationRoute();
        route.update(START, GOAL, 65, 1, HALL);
        assertEquals(66, route.points.size());
        route.invalidate();
        assertTrue(route.points.isEmpty());
        route.update(START, GOAL, 65, 1, (x, y, z) -> x >= 64 ? UNKNOWN : HALL.at(x, y, z));
        assertEquals("unreachable", route.status);
        assertEquals(Reason.UNKNOWN, route.reason);
        assertEquals(0, route.visits);
        assertEquals(1, route.replans);
        assertTrue(route.points.isEmpty());
        for (int i = 0; i < 19; i++) {
            route.update(START, GOAL, 65, 1, (x, y, z) -> fail("unexpected retry before tick 20"));
        }
        route.update(START, GOAL, 65, 1, HALL);
        assertEquals("active", route.status);
        assertEquals(Reason.NONE, route.reason);
        assertEquals(2, route.replans);
        assertEquals(66, route.points.size());
    }

    @Test
    void replacementAtTheSameCoordinatesForcesAnImmediateFreshSearch() {
        val route = new NavigationRoute();
        route.update(START, GOAL, 65, 1, HALL);
        assertEquals(66, route.points.size());
        // The replacement is already loaded, but its new wall lies beyond the next rotating check.
        route.invalidate();
        route.update(START, GOAL, 65, 1, (x, y, z) -> x == 32 ? BLOCKED : HALL.at(x, y, z));
        assertEquals(1, route.replans);
        assertEquals(Reason.NO_PATH, route.reason);
        assertTrue(route.points.isEmpty());
    }
}
