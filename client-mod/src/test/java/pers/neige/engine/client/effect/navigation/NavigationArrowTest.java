package pers.neige.engine.client.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.joml.Matrix4fc;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.navigation.NavigationRoute.Cell;

class NavigationArrowTest {
    private static final float EPSILON = 1.0E-5f;

    @Test
    void pointsAtTheFirstHorizontalCornerOnlyWhileItRemainsAhead() {
        val corner = new Cell(-4, 2, 8);
        val path = List.of(new Cell(-6, 1, 8), new Cell(-5, 2, 8), corner, new Cell(-4, 2, 7), new Cell(-4, 2, 6));
        assertEquals(corner, NavigationArrow.turn(path));
        assertNull(NavigationArrow.turn(path.subList(2, 5)));
        assertNull(NavigationArrow.turn(path.subList(0, 3)));
        assertNull(NavigationArrow.turn(List.of()));
    }

    @Test
    void cutsAnAlreadyPassedTurnAndDropsTheLineBeforeTheNextPlannerTick() {
        val start = new Cell(0, 0, 0);
        val corner = new Cell(1, 0, 0);
        val goal = new Cell(1, 0, 2);
        val path = List.of(start, corner, new Cell(1, 0, 1), goal);
        assertSame(path, NavigationArrow.remaining(path, start, goal));
        assertEquals(corner, NavigationArrow.turn(path));
        // At (1.5, 0, .8) the old corner center is behind the player, but the goal is ahead.
        val trimmed = NavigationArrow.remaining(path, corner, goal);
        assertEquals(path.subList(1, 4), trimmed);
        assertNull(NavigationArrow.turn(trimmed));
        assertTrue(NavigationArrow.remaining(path, new Cell(2, 0, 1), goal).isEmpty());
        assertTrue(NavigationArrow.remaining(path, start, new Cell(160, 0, 0)).isEmpty());
    }

    @Test
    void keepsTheTipAndTailInsideNarrowFirstPersonViews() {
        for (float degrees : new float[]{70, 30, 7}) {
            float scale = NavigationArrow.viewScale(degrees);
            if (degrees == 70) assertEquals(1f, scale);
            assertTrue(scale > 0 && scale <= 1);
            val pose = NavigationArrow.placement(true, degrees, new Vector3f(0, 0, 1), new Vector3f(0, 1, 0),
                0, 0, 0, 1, 0, 0);
            val middle = assertDirection(pose, new Vector3f(1, 0, 0), .2f * scale);
            assertEquals(-.22f * scale, middle.y, EPSILON);
            assertTrue(-middle.y + .1 * scale < (.75 - .1 * scale) * Math.tan(Math.toRadians(degrees / 2)));
        }
    }

    @Test
    void firstPersonStaysBelowTheViewAndBeyondTheNearPlaneWhileLookingDown() {
        for (val forward : List.of(new Vector3f(0, 0, 1), new Vector3f(0, -1, 0), new Vector3f(0, 1, 0))) {
            val up = new Vector3f(0, forward.z, -forward.y);
            for (val goal : List.of(new Vector3f(160, 0, 0), new Vector3f(0, 6, 0), new Vector3f(0, -1, -4))) {
                val pose = NavigationArrow.placement(true, 70, forward, up, 0, -1.62, 0, goal.x, goal.y, goal.z);
                val midpoint = assertDirection(pose, goal, .2f);
                assertEquals(.75f, midpoint.dot(forward), EPSILON);
                assertEquals(-.22f, midpoint.dot(up), EPSILON);
                assertTrue(midpoint.dot(forward) - .1f > .05f);
            }
        }
    }

    @Test
    void frontAndRearThirdPersonKeepTheSameWorldDirectionAboveTheInterpolatedPlayer() {
        val target = new Vector3f(-5, 1, 3);
        for (int side : new int[] {-1, 1}) {
            val pose = NavigationArrow.placement(false, 70, new Vector3f(0, 0, side), new Vector3f(0, 1, 0),
                .25, -1.62, 4 * side, target.x, target.y, target.z);
            val midpoint = assertDirection(pose, target, .8f);
            assertTrue(midpoint.distance(.25f, .63f, 4 * side) < EPSILON);
        }
    }

    private static @NonNull Vector3f assertDirection(@NonNull Matrix4fc matrix, @NonNull Vector3fc goal, float length) {
        val tip = matrix.transformPosition(0, 0, .5f, new Vector3f());
        val tail = matrix.transformPosition(0, 0, -.5f, new Vector3f());
        val axis = new Vector3f(tip).sub(tail);
        assertEquals(length, axis.length(), EPSILON);
        assertEquals(1, axis.normalize().dot(new Vector3f(goal).normalize()), EPSILON);
        return tip.lerp(tail, .5f);
    }

    @Test
    void fitsTheMeasuredTipAndTailOfAnOffCenterModelWithoutCrossingTheCamera() {
        val bounds = new NavigationArrow.Bounds();
        bounds.include(-1, -4, 9);
        bounds.include(5, 0, 9);
        bounds.include(2, 2, 17);
        bounds.include(6, 4, 17);
        bounds.include(28, 0, 13);
        val shape = bounds.shape();
        assertNotNull(shape);
        assertEquals(new Vector3f(2, -2, 9), shape.tail());
        assertEquals(new Vector3f(4, 3, 17), shape.tip());
        val fit = shape.fit();
        val tip = fit.transformPosition(shape.tip(), new Vector3f());
        val tail = fit.transformPosition(shape.tail(), new Vector3f());
        assertTrue(tip.z > 0 && tail.z < 0);
        assertEquals(0, tip.x, EPSILON);
        assertEquals(0, tip.y, EPSILON);
        assertTrue(new Vector3f(tip).add(tail).length() < EPSILON);
        val furthest = fit.transformPosition(28, 0, 13, new Vector3f());
        assertTrue(.75f - .2f * furthest.length() > .05f);
    }

    @Test
    void invalidCoordinatesAndZeroDepthCannotReplaceTheBuiltinPointer() {
        val bounds = new NavigationArrow.Bounds();
        assertNull(bounds.shape());
        bounds.include(1, 2, 3);
        bounds.include(9, 4, 3);
        assertNull(bounds.shape());
        assertThrows(IllegalArgumentException.class, () -> bounds.include(Float.NaN, 1, 2));
        assertThrows(IllegalArgumentException.class, () -> bounds.include(1, Float.POSITIVE_INFINITY, 2));
        assertThrows(IllegalArgumentException.class, () -> bounds.include(1, 2, Float.NEGATIVE_INFINITY));
    }
}
