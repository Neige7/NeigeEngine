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

class NavigationHazardTest {
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Cell NEXT = new Cell(1, 1, 0);
    private static final @NonNull Cell GOAL = new Cell(4, 1, 0);
    private static final @NonNull Terrain HALL = (x, y, z) ->
        z != 0 || x < 0 || x > 4 ? BLOCKED : y <= 0 ? FLOOR : OPEN;

    private static @NonNull Terrain at(@NonNull Terrain base, int x, int y, @NonNull Block block) {
        return (i, j, k) -> i == x && j == y && k == 0 ? block : base.at(i, j, k);
    }

    private static @NonNull NavigationRoute plan(@NonNull Cell from, @NonNull Cell to, @NonNull Terrain terrain) {
        val route = new NavigationRoute();
        route.update(from, to, Math.hypot(to.x() - from.x(), to.y() - from.y()), 0.25, terrain);
        return route;
    }

    private static void assertClosed(@NonNull NavigationRoute route) {
        assertEquals("unreachable", route.status);
        assertEquals(Reason.NO_PATH, route.reason);
        assertTrue(route.points.isEmpty());
    }

    @Test
    void hazardsPermitEscapeButNeverAnAdjacentGoalOrSecondHazard() {
        for (int y = 0; y <= 2; y++) {
            val hazard = y == 0 ? HAZARD_FLOOR : HAZARD_OPEN;
            val origin = at(HALL, 0, y, hazard);
            assertEquals(5, plan(START, GOAL, origin).points.size());
            assertClosed(plan(NEXT, START, origin));
            assertClosed(plan(START, GOAL, at(origin, 1, y, hazard)));
        }
        assertClosed(plan(START, GOAL, at(HALL, 0, 0, HAZARD_OPEN)));
        assertClosed(plan(START, GOAL, at(HALL, 0, 1, HAZARD_FLOOR)));
        assertClosed(plan(START, GOAL, at(HALL, 0, 2, BLOCKED)));
    }

    @Test
    void checksBothLandingsAndTheSpaceSweptAboveEachLowerStep() {
        val ridge = at(HALL, 2, 1, FLOOR);
        val crest = new Cell(2, 2, 0);
        assertEquals(crest, plan(START, GOAL, ridge).points.get(2));
        assertEquals(3, plan(crest, GOAL, at(ridge, 2, 1, HAZARD_FLOOR)).points.size());
        // A hazard in either low column at y=3 is above normal head height, but crossed on the step.
        assertClosed(plan(START, GOAL, at(ridge, 1, 3, HAZARD_OPEN)));
        assertClosed(plan(START, GOAL, at(ridge, 3, 3, HAZARD_OPEN)));
        for (int x = 2; x <= 3; x++) {
            int floor = x == 2 ? 1 : 0;
            assertClosed(plan(START, GOAL, at(ridge, x, floor, HAZARD_FLOOR)));
            assertClosed(plan(START, GOAL, at(ridge, x, floor + 1, HAZARD_OPEN)));
            assertClosed(plan(START, GOAL, at(ridge, x, floor + 2, HAZARD_OPEN)));
        }
        val trapped = at(at(ridge, 1, 1, HAZARD_OPEN), 1, 3, FLOOR);
        assertClosed(plan(NEXT, GOAL, trapped));
    }

    @Test
    void rechecksTheRemainingRouteFromAHazardAndRecoversAfterThePassageClears() {
        val route = plan(START, GOAL, HALL);
        val origin = at(HALL, 1, 1, HAZARD_OPEN);
        for (int i = 0; i < 5; i++) route.update(NEXT, GOAL, 3, 0.25, origin);
        assertEquals(NEXT, route.points.getFirst());
        assertEquals(0, route.replans);
        val closed = at(origin, 2, 1, HAZARD_OPEN);
        for (int i = 0; i < 5; i++) route.update(NEXT, GOAL, 3, 0.25, closed);
        assertClosed(route);
        for (int i = 0; i < 20; i++) route.update(NEXT, GOAL, 3, 0.25, origin);
        assertEquals(4, route.points.size());
        assertEquals(GOAL, route.points.getLast());
        assertEquals(2, route.replans);
    }

    @Test
    void takesASidePassageThenReplansFromTheClearedCell() {
        Terrain lanes = (x, y, z) -> HALL.at(x, y, z == 1 ? 0 : z);
        val route = plan(START, GOAL, lanes);
        val hot = at(lanes, 2, 0, HAZARD_FLOOR);
        val middle = new Cell(2, 1, 0);
        assertTrue(route.points.contains(middle));
        for (int i = 0; i < 5; i++) route.update(START, GOAL, 4, 0.25, hot);
        assertEquals(7, route.points.size());
        assertFalse(route.points.contains(middle));
        for (int i = 0; i < 5; i++) route.update(middle, GOAL, 2, 0.25, lanes);
        assertEquals(3, route.points.size());
        assertEquals(middle, route.points.getFirst());
        assertEquals(2, route.replans);
    }

    @Test
    void aTrimmedGoalOutsideTheArrivalRadiusIsNotAnEscape() {
        val route = plan(START, GOAL, HALL);
        val hazardous = at(HALL, 4, 0, HAZARD_FLOOR);
        for (int i = 0; i < 5; i++) route.update(GOAL, GOAL, 0.5, 0.25, hazardous);
        assertClosed(route);
        route.update(GOAL, GOAL, 0.25, 0.25, hazardous);
        assertEquals("arrived", route.status);
    }
}
