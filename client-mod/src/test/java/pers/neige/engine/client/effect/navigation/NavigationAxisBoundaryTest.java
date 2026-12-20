package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import java.util.ArrayList;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Terrain;

/** 同轴直路在远处受阻时，仍须保留前段侧路、复查台阶净空，并与绕行共用出队预算。 */
class NavigationAxisBoundaryTest {
    private static final @NonNull Cell START = new Cell(0, 1, 0);
    private static final @NonNull Cell GOAL = new Cell(156, 1, 0);

    // 两条巷子仅在入口和终点相通。直路到 x=128 才受阻，另一条巷子的入口有一级台阶。
    private static @NonNull Terrain lanes(int entrance) {
        return (x, y, z) -> {
            if (x < 0 || x > GOAL.x()) return BLOCKED;
            if (z == 1 && x == entrance) return y <= 1 ? FLOOR : OPEN;
            if (z == 0 && x != 128 || z == 2 && x >= entrance || z == 1 && x == GOAL.x()) {
                return y <= 0 ? FLOOR : OPEN;
            }
            return BLOCKED;
        };
    }

    private static void checkDetour(@NonNull NavigationRoute route, int from, int entrance) {
        val expected = new ArrayList<Cell>();
        for (int x = from; x <= entrance; x++) expected.add(new Cell(x, 1, 0));
        expected.add(new Cell(entrance, 2, 1));
        for (int x = entrance; x <= GOAL.x(); x++) expected.add(new Cell(x, 1, 2));
        expected.add(new Cell(GOAL.x(), 1, 1));
        expected.add(GOAL);
        assertEquals("active", route.status);
        assertEquals(Reason.NONE, route.reason);
        assertEquals(expected, route.points);
        assertTrue(route.visits > 0 && route.visits <= 384);
    }

    @Test
    void takesTheOnlyExitAtTheStartForAnExactly160StepDetour() {
        val route = new NavigationRoute();
        route.update(START, GOAL, 156, 1, lanes(0));
        checkDetour(route, 0, 0);
    }

    @Test
    void replansFromTheMovedPositionAndWithdrawsAnUnverifiedStep() {
        val route = new NavigationRoute();
        route.update(START, GOAL, 156, 1, (x, y, z) -> y <= 0 ? FLOOR : OPEN);
        assertEquals(157, route.points.size());
        val moved = new Cell(32, 1, 0);
        val detour = lanes(64);
        for (int i = 0; i < 75; i++) route.update(moved, GOAL, 124, 1, detour);
        checkDetour(route, 32, 64);

        // 直行时不占用这格，抬脚进入侧路时才需要确认头顶净空。
        Terrain missing = (x, y, z) -> x == 64 && y == 3 && z == 0 ? UNKNOWN : detour.at(x, y, z);
        for (int i = 0; i < 75; i++) route.update(moved, GOAL, 124, 1, missing);
        assertEquals("unreachable", route.status);
        assertEquals(Reason.UNKNOWN, route.reason);
        assertTrue(route.points.isEmpty());
        for (int i = 0; i < 20; i++) route.update(moved, GOAL, 124, 1, detour);
        checkDetour(route, 32, 64);
    }

    @Test
    void distinguishesAnExhaustedCorridorFromAnExhaustedBudget() {
        // 封墙前分别有 384 和 387 个可达落点，所有落点都在 160 步限制内。
        for (int wall : new int[]{128, 129}) {
            val route = new NavigationRoute();
            route.update(START, GOAL, 156, 1, (x, y, z) ->
                x < 0 || x == wall || Math.abs(z) > 1 ? BLOCKED : y <= 0 ? FLOOR : OPEN);
            assertEquals(384, route.visits);
            assertEquals(wall == 128 ? Reason.NO_PATH : Reason.BUDGET, route.reason);
            assertTrue(route.points.isEmpty());
        }
    }
}
