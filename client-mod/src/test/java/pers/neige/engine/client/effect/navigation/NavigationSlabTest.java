package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Block;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

class NavigationSlabTest {
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Cell HIGH = new Cell(1, 2, 0);

    private static @NonNull NavigationRoute plan(@NonNull Cell from, @NonNull Cell to, @NonNull Terrain terrain) {
        val route = new NavigationRoute();
        route.update(from, to, from.estimate(to), .25, terrain);
        return route;
    }

    private static @NonNull Terrain stair(@NonNull Block lower, @NonNull Block upper) {
        return (x, y, z) -> z != 0 || x < 0 || x > 1 ? BLOCKED :
            y > x ? OPEN : x == 0 ? lower : upper;
    }

    @Test
    void levelSupportWorksAtEitherEndAndAlongThePathWithoutAdditionalReads() {
        for (int length : new int[]{1, 2, 64, 160}) {
            val goal = new Cell(length, 1, 0);
            int[] reads = {0};
            val route = plan(START, goal, (x, y, z) -> {
                reads[0]++;
                return y > 0 ? OPEN : x % 2 == 0 ? FLOOR : TOP_SLAB;
            });
            assertEquals(Reason.NONE, route.reason);
            assertEquals(length + 1, route.points.size());
            assertEquals(length + 1, route.visits);
            assertEquals(3 * (length + 1), reads[0]);
        }
    }

    @Test
    void aTopSlabIsNeitherAStepNorAPlaceToChangeHeight() {
        for (val lower : List.of(FLOOR, TOP_SLAB)) {
            for (val upper : List.of(FLOOR, TOP_SLAB)) {
                val terrain = stair(lower, upper);
                val expected = lower == FLOOR && upper == FLOOR ? Reason.NONE : Reason.NO_PATH;
                assertEquals(expected, plan(START, HIGH, terrain).reason);
                assertEquals(expected, plan(HIGH, START, terrain).reason);
            }
        }
        for (int height : new int[]{1, 2}) {
            val route = plan(START, new Cell(2, 1, 0), (x, y, z) -> {
                if (z != 0 || x < 0 || x > 2) return BLOCKED;
                if (x == 1 && y == height) return TOP_SLAB;
                return y > 0 ? OPEN : FLOOR;
            });
            assertEquals(Reason.NO_PATH, route.reason);
        }
    }

    @Test
    void changingTheDepartureSupportInvalidatesAnExistingStep() {
        val route = plan(START, HIGH, stair(FLOOR, FLOOR));
        assertEquals(List.of(START, HIGH), route.points);
        val changed = stair(TOP_SLAB, FLOOR);
        for (int i = 0; i < 5; i++) route.update(START, HIGH, 1.41, .25, changed);
        assertTrue(route.points.isEmpty());
        assertEquals(Reason.NO_PATH, route.reason);
    }

    @Test
    void losingAndRestoringTheLastSupportOnATurnRechecksTheSameGoal() {
        val goal = new Cell(4, 1, 4);
        Terrain road = (x, y, z) -> {
            if (x < 0 || x > 4 || z < 0 || z > 4 || z != 0 && x != 4) return BLOCKED;
            return y > 0 ? OPEN : TOP_SLAB;
        };
        val route = plan(START, goal, road);
        val path = route.points;
        assertEquals(9, path.size());
        assertEquals(new Cell(4, 1, 0), path.get(4));
        Terrain broken = (x, y, z) -> x == 4 && z == 4 && y == 0 ? BLOCKED : road.at(x, y, z);
        for (int i = 0; i < 5; i++) route.update(START, goal, 5.66, 1, broken);
        assertEquals(Reason.NO_PATH, route.reason);
        assertEquals(0, route.visits);
        assertTrue(route.points.isEmpty());
        for (int i = 0; i < 20; i++) route.update(START, goal, 5.66, 1, road);
        assertEquals(path, route.points);
        assertEquals(2, route.replans);
    }
}
