package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.navigation.NavigationRoute.Block.*;

import java.util.HashSet;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Reason;

class NavigationAxisTest {
    @Test
    void flatOpenLinesInspectOnlyTheNeededColumnsOnce() {
        for (int length : new int[]{4, 63, 64, 65, 158, 159, 160}) {
            for (val end : new Cell[]{new Cell(length, 1, 0), new Cell(-length, 1, 0),
                    new Cell(0, 1, length), new Cell(0, 1, -length)}) {
                val route = new NavigationRoute();
                val reads = new HashSet<Cell>();
                route.update(new Cell(0, 1, 0), end, length, 1, (x, y, z) -> {
                    assertTrue(reads.add(new Cell(x, y, z)), "duplicate terrain read");
                    return y <= 0 ? FLOOR : OPEN;
                });
                assertEquals(Reason.NONE, route.reason);
                assertEquals(length + 1, route.visits);
                assertEquals(length + 1, route.points.size());
                assertEquals(3 * (length + 1), reads.size());
                for (int i = 0; i <= length; i++) {
                    val cell = new Cell(i * end.x() / length, 1, i * end.z() / length);
                    assertEquals(cell, route.points.get(i));
                    for (int y = 0; y <= 2; y++) assertTrue(reads.contains(new Cell(cell.x(), y, cell.z())));
                }
            }
        }
    }

    @Test
    void aBlockedLineCanLeaveAHazardThroughTheOnlyExitBehindTheStart() {
        val route = new NavigationRoute();
        val start = new Cell(0, 1, 0);
        val goal = new Cell(6, 1, 0);
        int[] probes = {0};
        route.update(start, goal, 6, 1, (x, y, z) -> {
            if (x == 4 && z == 0) {
                probes[0]++;
                return UNKNOWN;
            }
            if (x < -1 || x > 6 || z < 0 || z > 2 || z == 1 && x != -1 && x != 6) return BLOCKED;
            if (x == 0 && z == 0 && y == 0) return HAZARD_FLOOR;
            return y <= 0 ? FLOOR : OPEN;
        });
        assertEquals(Reason.NONE, route.reason);
        assertEquals(1, probes[0]);
        assertEquals(13, route.points.size());
        assertEquals(new Cell(-1, 1, 0), route.points.get(1));
        assertEquals(goal, route.points.getLast());
    }

    @Test
    void aForwardStepThatMissesTheLowerBoundMayStillBeTheOnlyExit() {
        val route = new NavigationRoute();
        val start = new Cell(0, 1, 0);
        val goal = new Cell(4, 1, 0);
        // The last level step cannot go straight down two blocks. The side stair starts on that high column.
        route.update(start, goal, 4, 1, (x, y, z) -> {
            if (x < 0 || x > 4 || z < 0 || z > 1 || z == 1 && x < 3) return BLOCKED;
            int floor = x == 3 && z == 0 ? 2 : x == 2 || z == 1 ? 1 : 0;
            return y <= floor ? FLOOR : OPEN;
        });
        assertEquals(Reason.NONE, route.reason);
        assertEquals(7, route.points.size());
        assertEquals(new Cell(3, 3, 0), route.points.get(3));
        assertEquals(new Cell(3, 2, 1), route.points.get(4));
        assertEquals(goal, route.points.getLast());
    }
}
