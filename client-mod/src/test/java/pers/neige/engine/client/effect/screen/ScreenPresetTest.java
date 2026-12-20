package pers.neige.engine.client.effect.screen;

import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class ScreenPresetTest {
    @Test
    void limitsTheColorCopyBeforeAllocatingGpuMemory() {
        assertTrue(ScreenPreset.supportsTarget(854, 480, true));
        assertTrue(ScreenPreset.supportsTarget(4096, 2160, true));
        assertFalse(ScreenPreset.supportsTarget(4096, 2161, true));
        assertFalse(ScreenPreset.supportsTarget(65536, 65536, true));
        assertFalse(ScreenPreset.supportsTarget(854, 480, false));
        assertFalse(ScreenPreset.supportsTarget(854, 0, true));
        assertFalse(ScreenPreset.supportsTarget(-1, 480, true));
    }

    @Test
    void fadesUseSmoothBoundedAlpha() {
        val preset = ScreenPreset.read(new NbtCompound().putInt("duration-ticks", 40).putInt("fade-in-ticks", 8)
            .putInt("fade-out-ticks", 12).putString("tint", "#80ff2010").putString("vignette", "#112233"));
        assertEquals(0, preset.progress(0));
        assertEquals(0.5f, preset.progress(4));
        assertEquals(1, preset.progress(20));
        assertEquals(0.5f, preset.progress(34));
        assertEquals(0, preset.progress(40));
        assertEquals(0x40ff2010, ScreenPreset.opacity(preset.tint(), preset.progress(4)));
        assertEquals(0xff112233, preset.vignette());
    }

    @Test
    void maskIsClearAtCenterAndOpaqueInCorners() {
        assertEquals(0, ScreenPreset.mask(0, 0) >>> 24);
        assertTrue((ScreenPreset.mask(1, 0) >>> 24) > 0);
        assertEquals(255, ScreenPreset.mask(1, 1) >>> 24);
        assertEquals(ScreenPreset.mask(0.75, 0.5), ScreenPreset.mask(-0.75, -0.5));
    }

    @Test
    void stopsAtMaximumDurationAndRejectsUnknownSettings() {
        val preset = ScreenPreset.read(new NbtCompound().putInt("duration-ticks", 9000)
            .putInt("fade-in-ticks", -1).putInt("fade-out-ticks", 0).putString("transition", "wipe"));
        assertEquals(1200, preset.duration());
        assertEquals(1, preset.progress(0));
        assertEquals(0, preset.progress(1200));
        assertEquals(ScreenPreset.Transition.WIPE, preset.transition());
        assertThrows(IllegalArgumentException.class, () -> ScreenPreset.read(new NbtCompound().putString("tint", "#bad")));
        assertThrows(IllegalArgumentException.class, () -> ScreenPreset.read(new NbtCompound().putString("transition", "unknown")));
    }
}
