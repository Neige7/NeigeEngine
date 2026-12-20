package pers.neige.engine.common.network;

import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class LayerCommandTest {
    @Test
    void acceptsOnlyBoundedOverridesAndResets() {
        assertEquals(new LayerCommand("arm", "spin", 5, 0.5f, 40),
            LayerCommand.parse("layer-set arm spin 5 0.5 40".split(" ")));
        assertEquals("arm", LayerCommand.parse("layer-clear arm".split(" ")).bone());
        assertEquals("", LayerCommand.parse(new String[]{"layer-clear"}).bone());
        for (final var text : new String[]{"layer-set arm", "layer-set arm hit 21", "layer-set arm hit 0 NaN",
            "layer-set arm hit 0 Infinity", "layer-set arm hit 0 0", "layer-set arm hit 0 1 -1",
            "layer-set arm hit x", "layer-clear a b"}) assertNull(LayerCommand.parse(text.split(" ")));
    }

    @Test
    void loadsNestedClipRulesAndRejectsInvalidControllers() {
        final var data = NbtCompound.fromMap(Map.of("arm", Map.of("state-clips", Map.of("idle", "sway"),
            "weapon-clips", Map.of("minecraft:iron_sword", Map.of("attack", "slash")),
            "blend-ticks", 3, "speed", 1.5)));
        final var preset = new NbtCompound().putCompound("animation-layers", data);
        final var rule = LayerCommand.controllers(preset).getFirst();
        assertEquals(new LayerCommand("arm", "sway", 3, 1.5f, 0), rule.play("sway"));
        data.getCompound("arm").putInt("speed", 0);
        assertThrows(IllegalArgumentException.class, () -> LayerCommand.controllers(preset));
        data.getCompound("arm").putInt("speed", 1).getCompound("state-clips").remove("idle");
        assertThrows(IllegalArgumentException.class, () -> LayerCommand.controllers(preset));
    }
}
