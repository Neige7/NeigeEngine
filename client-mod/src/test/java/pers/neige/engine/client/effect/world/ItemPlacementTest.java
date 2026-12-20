package pers.neige.engine.client.effect.world;

import lombok.val;
import org.joml.Vector3f;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class ItemPlacementTest {
    @Test
    void partsAndTransformOrder() {
        val view = new NbtCompound().putDouble("scale", 2).putDouble("roll", 90).putDouble("y", 1);
        val position = ItemPlacement.parse("gui", view).transform().transformPosition(new Vector3f(1, 0, 0));
        assertEquals(0f, position.x, 0.00001f);
        assertEquals(3f, position.y, 0.00001f);
        assertEquals("body", ItemPlacement.parse("chest", view).part());
        assertEquals("both-legs", ItemPlacement.parse("feet", view).part());
        assertEquals("left-arm", ItemPlacement.parse("chest", view.putString("part", "left-arm")).part());
    }

    @Test
    void frameAndArmorKeepIndependentScaleAndOffsets() {
        val frame = ItemPlacement.parse("fixed", new NbtCompound().putDouble("scale", 0.5).putDouble("y", -0.125));
        val chest = ItemPlacement.parse("chest", new NbtCompound());
        assertEquals(0.375f, frame.transform().transformPosition(new Vector3f(0, 1, 0)).y);
        assertEquals(1f, chest.transform().transformPosition(new Vector3f(0, 1, 0)).y);
    }

    @Test
    void rejectsInvalidPlacement() {
        assertThrows(IllegalArgumentException.class, () -> ItemPlacement.parse("invalid", new NbtCompound()));
        assertThrows(IllegalArgumentException.class, () -> ItemPlacement.parse("head",
            new NbtCompound().putDouble("roll", Double.NaN)));
        assertThrows(IllegalArgumentException.class, () -> ItemPlacement.parse("head",
            new NbtCompound().putString("part", "invalid")));
    }
}
