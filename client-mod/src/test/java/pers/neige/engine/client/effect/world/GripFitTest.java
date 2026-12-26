package pers.neige.engine.client.effect.world;

import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class GripFitTest {
    @Test void carryAndReleaseLeaveNoGripSnap() {
        var shoulder = new org.joml.Matrix4f().translation(4, 39, 6);
        var right = new org.joml.Matrix4f().translation(4, 22, -3);
        var left = new org.joml.Matrix4f().translation(8, 22, 0);
        assertSame(shoulder, GripFit.apply(shoulder, right, left, 11f));
        var main = new org.joml.Matrix4f().translation(4, 21, -2).rotateY(.7f);
        var fit = GripFit.apply(main, right, left, 11f);
        var joined = fit.transformPosition(new Vector3f(0,5,0));
        assertTrue(joined.distance(new Vector3f(8,22,0)) < 0.00001f);
        assertEquals(0f, fit.getTranslation(new Vector3f()).distance(right.getTranslation(new Vector3f())));
        assertTrue(GripFit.apply(main, right, right, 11f).isFinite());
        assertSame(main.zero(), GripFit.apply(main, right, left, 11f));
    }

    @Test void scalesHandAxesSeparatelyBeforeRotation() {
        var data = new NbtCompound().putDouble("scale-x", 1.25).putDouble("scale-y", 1.25)
                .putDouble("scale-z", 1.5).putDouble("pitch", -90).putDouble("y", 0.125);
        for (var name : new String[]{"first-person-right", "first-person-left", "third-person-right", "third-person-left"}) {
            var p = ItemPlacement.parse(name, data).transform().transformPosition(new Vector3f(1, 1, 1));
            assertEquals(1.25f, p.x, 0.00001f);
            assertEquals(1.625f, p.y, 0.00001f);
            assertEquals(-1.25f, p.z, 0.00001f);
        }
        assertThrows(IllegalArgumentException.class, () -> ItemPlacement.parse("gui", data.putDouble("scale-z", 0)));
    }
}
