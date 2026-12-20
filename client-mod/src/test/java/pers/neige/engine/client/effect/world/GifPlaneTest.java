package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.Map;
import lombok.val;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.GifFacing;
import static org.junit.jupiter.api.Assertions.*;

class GifPlaneTest {
    private static final float EPSILON = 0.00001f;

    @Test void defaultBillboardKeepsRollAndFollowsCamera() {
        val plane = new GifPlane(GifFacing.parse(Map.of("roll", 90)));
        val camera = new Quaternionf();
        val first = plane.axes(camera);
        assertEquals(1, first.m22(), EPSILON);
        assertEquals(1, first.m01(), EPSILON);
        val next = plane.axes(camera.rotationY((float) Math.PI / 2));
        assertEquals(1, next.m20(), EPSILON);
        assertEquals(1, next.m01(), EPSILON);
        assertEquals(1, first.m22(), EPSILON);
    }

    @Test void fixedPlaneUsesMinecraftAxesAndRollEvenAsCameraTurns() {
        val plane = new GifPlane(GifFacing.parse(Map.of("facing", "fixed", "yaw", 30, "pitch", 15, "roll", 20)));
        val basis = plane.axes(new Quaternionf());
        assertSame(basis, plane.axes(new Quaternionf().rotationXYZ(0.3f, 1.1f, -0.4f)));
        // Reconstruct the two edges and their cross product from the same four-corner layout as WorldSprite.
        val bottomLeft = basis.transformPosition(-1, -1, 0, new Vector3f());
        val right = basis.transformPosition(1, -1, 0, new Vector3f()).sub(bottomLeft).normalize();
        val up = basis.transformPosition(-1, 1, 0, new Vector3f()).sub(bottomLeft).normalize();
        val normal = new Vector3f(right).cross(up);
        assertEquals(-0.482963f, normal.x, EPSILON);
        assertEquals(-0.258819f, normal.y, EPSILON);
        assertEquals(0.836516f, normal.z, EPSILON);
        assertEquals(0.330366f, right.y, EPSILON);
        val state = new JsonObject();
        plane.describe(state);
        assertFalse(state.has("normal-x"));
        plane.rendered(basis);
        plane.describe(state);
        assertEquals("fixed", state.get("facing").getAsString());
        assertEquals(normal.x, state.get("normal-x").getAsFloat(), EPSILON);
        assertEquals(right.y, state.get("right-y").getAsFloat(), EPSILON);
    }

    @Test void verticalPlanesAndWrappedAnglesStayFinite() {
        val camera = new Quaternionf();
        for (int pitch : new int[]{-90, 90}) {
            val plane = new GifPlane(GifFacing.parse(Map.of("facing", "fixed", "pitch", pitch, "yaw", 450, "roll", -720)));
            val axes = plane.axes(camera);
            assertEquals(-pitch / 90f, axes.m21(), EPSILON);
            assertEquals(1, axes.m02(), EPSILON);
        }
        assertThrows(IllegalArgumentException.class, () -> GifFacing.parse(Map.of("roll", Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> GifFacing.parse(Map.of("facing", "fixed", "yaw", "Infinity")));
        assertThrows(IllegalArgumentException.class, () -> GifFacing.parse(Map.of("facing", "camera", "yaw", 1)));
    }
}
