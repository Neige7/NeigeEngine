package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationLine.Section;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;

class NavigationLineTest {
    private static final @NonNull Cell CENTER = new Cell(0, 0, 0);
    private static final double EPSILON = 1e-7;

    @Test
    void reusesStationaryGeometryButDropsOldStepsAfterTrimmingOrLosingTheRoute() {
        val path = List.of(CENTER, new Cell(1, 0, 0), new Cell(2, 0, 0));
        val original = NavigationLine.of(path, null);
        assertSame(original, NavigationLine.of(path, original));
        val remaining = NavigationLine.of(path.subList(1, 3), original);
        assertNotSame(original, remaining);
        assertEquals(1.5, remaining.points().get(0).getAsJsonArray().get(0).getAsDouble());
        assertEquals(3, original.sections.size());
        assertTrue(NavigationLine.of(List.of(CENTER), remaining).sections.isEmpty());
        assertEquals(0, NavigationLine.of(List.of(), remaining).points().size());
    }

    @Test
    void rightAngleSectionsMeetBothStripsAtTheirFullWidth() {
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                for (int turn : new int[] {-1, 1}) {
                    int nextX = -dz * turn, nextZ = dx * turn;
                    val path = List.of(new Cell(-dx, 0, -dz), CENTER, new Cell(nextX, 0, nextZ));
                    val line = NavigationLine.of(path, null);
                    assertEquals(3, line.sections.size());
                    val corner = line.sections.get(1);
                    checkEdges(corner, dx, dz);
                    checkEdges(corner, nextX, nextZ);
                    assertEquals(0.5, (corner.leftX() + corner.rightX()) / 2, EPSILON);
                    assertEquals(0.5, (corner.leftZ() + corner.rightZ()) / 2, EPSILON);
                }
            }
        }
    }

    private static void checkEdges(@NonNull Section section, int dx, int dz) {
        double width = (section.leftZ() - section.rightZ()) * dx - (section.leftX() - section.rightX()) * dz;
        assertEquals(0.16, width, EPSILON);
    }

    @Test
    void bothRisersStayOutsideTheStoneAtLargeWorldCoordinates() {
        int x = 29_999_996, z = -29_999_996;
        for (int dx = -1; dx <= 1; dx++) {
            for (int dz = -1; dz <= 1; dz++) {
                if (Math.abs(dx) + Math.abs(dz) != 1) continue;
                val path = List.of(new Cell(x, -50, z), new Cell(x + dx, -49, z + dz),
                    new Cell(x + 2 * dx, -50, z + 2 * dz));
                val line = NavigationLine.of(path, null);
                val points = line.points();
                double[] distance = {0, 0.475, 0.475, 1, 1.525, 1.525, 2};
                assertEquals(distance.length, points.size());
                for (int i = 0; i < points.size(); i++) {
                    val p = points.get(i).getAsJsonArray();
                    assertEquals(x + 0.5 + distance[i] * dx, p.get(0).getAsDouble(), EPSILON);
                    assertEquals(i >= 2 && i <= 4 ? -48.975 : -49.975, p.get(1).getAsDouble(), EPSILON);
                    assertEquals(z + 0.5 + distance[i] * dz, p.get(2).getAsDouble(), EPSILON);
                    checkEdges(line.sections.get(i), dx, dz);
                }
            }
        }
    }

    @Test
    void eachStepUsesAtMostThreeQuads() {
        val steps = new ArrayList<Cell>();
        for (int i = 0; i <= NavigationRoute.MAX_STEPS; i++) steps.add(new Cell(i, i % 2, 0));
        val line = NavigationLine.of(List.copyOf(steps), null);
        assertEquals(3 * NavigationRoute.MAX_STEPS + 1, line.sections.size());
    }
}
