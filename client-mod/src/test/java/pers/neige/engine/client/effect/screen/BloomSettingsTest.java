package pers.neige.engine.client.effect.screen;

import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class BloomSettingsTest {
    private final NbtCompound options = new NbtCompound().putBoolean("enabled", true);
    private final NbtCompound model = new NbtCompound().putCompound("bloom", options);

    @Test
    void requiresExplicitOptInAndNonzeroContribution() {
        assertNull(BloomSettings.read(new NbtCompound()));
        assertNull(BloomSettings.read(new NbtCompound().putCompound("bloom", new NbtCompound())));
        assertNull(BloomSettings.read(new NbtCompound().putCompound("bloom", options.putBoolean("enabled", false))));
        options.putBoolean("enabled", true).putInt("intensity", 0);
        assertNull(BloomSettings.read(model));
        options.putInt("intensity", 1).putInt("near-strength", 0).putInt("far-strength", 0);
        assertNull(BloomSettings.read(model));
    }

    @Test
    void radiusRedistributesLightWithoutChangingTotalStrength() {
        val base = BloomSettings.read(model);
        assertEquals(.68f * 1.30f, base.near(), .0001f);
        assertEquals(.52f * 1.30f, base.far(), .0001f);
        options.putInt("radius", 4);
        val wide = BloomSettings.read(model);
        assertTrue(wide.far() > base.far());
        assertEquals(base.near() + base.far(), wide.near() + wide.far(), .0001f);
        options.putInt("near-strength", 0).putDouble("radius", .25);
        assertEquals(0, BloomSettings.read(model).near());
        assertEquals(base.far(), BloomSettings.read(model).far(), .0001f);
    }

    @Test
    void brightLayersKeepTheirEnergyAndObeyGlobalStop() {
        options.putInt("intensity", 4).putInt("radius", 4).putInt("near-strength", 2).putInt("far-strength", 2);
        val light = BloomSettings.read(model);
        assertEquals(16, light.total(), .0001);
        assertEquals(12.8, light.total() * light.farShare(BloomSettings.Quality.MEDIUM), .0001);
        assertEquals(0, light.farShare(BloomSettings.Quality.LOW));
        assertTrue(GlowProfile.OFF.models());
        assertFalse(GlowProfile.OFF.change("stop").change("radius@2").models());
        assertTrue(GlowProfile.OFF.change("stop").change("start").models());
        assertFalse(GlowProfile.OFF.change("set@enable=false").models());
    }

    @Test
    void rejectsInvalidPresetsBeforeDrawing() {
        assertThrows(IllegalArgumentException.class, () -> BloomSettings.read(new NbtCompound().putString("bloom", "on")));
        for (val key : new String[]{"intensity", "radius", "near-strength", "far-strength"}) {
            for (double n : new double[]{-1, 5, Double.NaN, Double.POSITIVE_INFINITY}) {
                val invalid = new NbtCompound().putBoolean("enabled", true).putDouble(key, n);
                assertThrows(IllegalArgumentException.class, () ->
                    BloomSettings.read(new NbtCompound().putCompound("bloom", invalid)));
            }
        }
        options.putInt("radius", 0);
        assertThrows(IllegalArgumentException.class, () -> BloomSettings.read(model));
    }

    @Test
    void unknownQualityDisablesBloom() {
        assertEquals(BloomSettings.Quality.OFF, BloomSettings.Quality.read("custom"));
        for (val quality : BloomSettings.Quality.values()) {
            assertEquals(quality, BloomSettings.Quality.read(" " + quality.name().toLowerCase(java.util.Locale.ROOT)));
        }
    }
}
