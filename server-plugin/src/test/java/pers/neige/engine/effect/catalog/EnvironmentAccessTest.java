package pers.neige.engine.effect.catalog;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.EnvironmentPreset;
import pers.neige.engine.common.network.ScreenShader;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class EnvironmentAccessTest {
    private static @NonNull NbtCompound preset() {
        return new NbtCompound().putString("type", "environment").putString("weather", "snow");
    }

    @Test
    void dottedRestrictedPresetsStayOutOfThePublicCamera(@TempDir @NonNull Path root) throws IOException {
        Files.writeString(Files.createDirectory(root.resolve("cameras")).resolve("public.yml"), "preview: {yaw: 7}\n");
        Files.writeString(Files.createDirectory(root.resolve("environments")).resolve("snow.yml"),
            "preview.snow: {weather: snow, condition: 'false'}\n");
        Files.writeString(Files.createDirectory(root.resolve("screen-effects")).resolve("fade.yml"),
            "preview.fade: {permission: test.fade}\n");
        val effects = EffectManager.publicData(ConfigFolder.loadPresets(root));
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        val link = new ClientLink("ready", "dev", 1, ClientCapabilities.SUPPORTED);
        val visible = access.visible(effects, link, 0, rule -> rule.check().test(null));
        val camera = new NbtCompound().putString("type", "camera").putInt("yaw", 7);
        assertEquals(new NbtCompound().putCompound("preview", camera), NbtCodec.decode(NbtCodec.encode(visible)));
        val allowed = access.visible(effects, link, 0, ignored -> true);
        assertEquals(preset(), allowed.getCompound("preview.snow"));
        assertEquals(new NbtCompound().putString("type", "screen"), allowed.getCompound("preview.fade"));
    }

    @Test
    void dottedScreenPresetSurvivesItsPrefix(@TempDir @NonNull Path root) throws IOException {
        Files.writeString(Files.createDirectory(root.resolve("screen-effects")).resolve("legacy.yml"),
            "demo.shade: {type: screen, condition: 'false'}\n");
        Files.writeString(Files.createDirectory(root.resolve("models")).resolve("base.yml"),
            "demo: {attachment.type: sound}\n");
        val definitions = ConfigFolder.loadPresets(root);
        assertEquals(List.of("demo", "demo.shade"), List.copyOf(definitions.getKeys(false)));
        assertEquals("sound", definitions.getConfigurationSection("demo").getString("attachment.type"));
        val effects = EffectManager.publicData(definitions);
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        assertFalse(access.allows("demo.shade", new ClientLink("ready", "dev", 1, ClientCapabilities.SUPPORTED),
            0, ignored -> false));
        assertFalse(effects.getCompound("demo.shade").contains("condition"));
    }

    @Test
    void catalogIsFilteredByFeatureAndPermissionWithoutSendingPermissionNames() throws IOException {
        val effects = new NbtCompound()
            .putCompound("model", new NbtCompound().putString("type", "model"))
            .putCompound("open", preset())
            .putCompound("restricted", preset().putString("permission", "test.weather"));
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        val legacy = new ClientLink("ready", "1.0.0", 1, 7);
        val enabled = new ClientLink("ready", "1.0.0", 1, ClientCapabilities.SUPPORTED);
        assertEquals(Set.of("model"), access.visible(effects, legacy, 0, ignored -> true).values().keySet());
        assertEquals(Set.of("model", "open"), access.visible(effects, enabled, 0, ignored -> false).values().keySet());
        assertEquals(Set.of("model", "open", "restricted"),
            access.visible(effects, enabled, 0, rule -> rule.id().equals("restricted")).values().keySet());
        assertFalse(effects.getCompound("restricted").contains("permission"));
        assertFalse(access.allows("restricted", enabled, 0, ignored -> false));
    }

    @Test
    void fixedGifsNeedBothMotionAndTheSeparateFacingBit() throws IOException {
        val effects = new NbtCompound()
            .putCompound("default", new NbtCompound().putString("type", "gif"))
            .putCompound("fixed", new NbtCompound().putString("type", "gif").putString("facing", "fixed"))
            .putCompound("camera", new NbtCompound().putString("type", "gif").putString("facing", "camera"))
            .putCompound("model", new NbtCompound().putString("type", "model"));
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        val legacy = new ClientLink("ready", "1.0.0", 1, ClientCapabilities.SUPPORTED);
        val facing = ClientCapabilities.WORLD_GIF_FACING;
        // KEYS has the same numeric value in the original capabilities word.
        assertTrue(legacy.supports(ClientCapabilities.KEYS));
        for (val extra : List.of(0, 2)) {
            assertEquals(Set.of("default", "camera", "model"),
                access.visible(effects, legacy, extra, ignored -> true).values().keySet());
            assertFalse(access.allows("fixed", legacy, extra, ignored -> true));
            assertTrue(access.allows("camera", legacy, extra, ignored -> false));
        }
        val current = new ClientLink("ready", "1.0.0", 1, ClientCapabilities.SUPPORTED);
        assertEquals(Set.of("default", "fixed", "camera", "model"),
            access.visible(effects, current, facing, ignored -> false).values().keySet());
        assertTrue(access.allows("fixed", current, facing, ignored -> false));
        assertFalse(access.allows("fixed", current, 0, ignored -> true));
        val missing = new ClientLink("ready", "1.0.0", 1, ClientCapabilities.SUPPORTED & ~ClientCapabilities.WORLD_MOTION);
        assertEquals(Set.of("model"), access.visible(effects, missing, facing, ignored -> true).values().keySet());
        for (val id : List.of("default", "camera", "fixed")) {
            assertFalse(access.allows(id, missing, facing, ignored -> true));
        }
        assertEquals(4, effects.values().size());
    }

    @Test
    void locatorTrailsNeedBothMotionAndLocatorSupport() throws IOException {
        val effects = new NbtCompound().putCompound("regular", new NbtCompound().putString("type", "trail"))
            .putCompound("blade", new NbtCompound().putString("type", "trail").putString("locator", "tip"));
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        for (val features : List.of(ClientCapabilities.WORLD_MOTION, ClientCapabilities.LOCATOR_TRAILS,
            ClientCapabilities.SUPPORTED & ~ClientCapabilities.LOCATOR_TRAILS)) {
            val old = new ClientLink("ready", "old", 1, features);
            assertEquals(Set.of("regular"), access.visible(effects, old, 0, ignored -> true).values().keySet());
            assertFalse(access.allows("blade", old, 0, ignored -> true));
        }
        val current = new ClientLink("ready", "dev", 1, ClientCapabilities.SUPPORTED);
        assertTrue(access.allows("blade", current, 0, ignored -> false));
        assertEquals("tip", access.visible(effects, current, 0, ignored -> false).getCompound("blade").getString("locator", ""));
    }

    @Test
    void malformedLocatorCannotBecomeAnOriginTrail() {
        for (val value : List.of("", "   ", 3, true, java.util.Map.of("field", 1))) {
            val preset = new NbtCompound().putString("type", "trail").put("locator", value);
            val effects = new NbtCompound().putCompound("blade", preset);
            assertThrows(IOException.class, () -> EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER));
        }
    }

    @Test
    void validPartialPresetsRetainVanillaDefaults() {
        val fog = EnvironmentPreset.parse(new NbtCompound().putString("fog-color", "#00A3e0").putDouble("fog-end", 16.5));
        assertEquals(EnvironmentPreset.Weather.INHERIT, fog.weather());
        assertEquals(-1, fog.time());
        assertEquals(0x00a3e0, fog.fogColor());
        assertEquals(0, fog.fogStart());
        assertEquals(16.5f, fog.fogEnd());
        assertEquals(60, fog.duration());
        assertEquals(new EnvironmentPreset(EnvironmentPreset.Weather.INHERIT, -1, 0x00a3e0, 0, 16.5f, false, 60), fog);
        assertEquals(23999, EnvironmentPreset.parse(preset().putInt("time", 23999)).time());
    }

    @Test
    void skyAndPostRequireBothTheirBaseFeatureAndTheNewCapability() throws IOException {
        val faces = new NbtCompound();
        for (val direction : List.of("north", "west", "up", "south", "down", "east")) {
            faces.putString(direction, "neigeengine:sky/" + direction + ".png");
        }
        val sky = new NbtCompound().putString("type", "environment").putCompound("skybox", faces);
        assertEquals("neigeengine:sky/east.png", EnvironmentPreset.parse(sky).skybox().getFirst());
        val post = new NbtCompound().putString("type", "screen").putString("shader", "ripple")
            .putDouble("intensity", 0.4).putString("permission", "test.post");
        assertEquals(0.4f, ScreenShader.parse(post).intensity());
        val effects = new NbtCompound().putCompound("sky", sky).putCompound("post", post)
            .putCompound("weather", preset()).putCompound("overlay", new NbtCompound().putString("type", "screen"));
        val access = EnvironmentAccess.compile(effects, PlayerAccessTest.COMPILER);
        int basic = ClientCapabilities.ENVIRONMENT | ClientCapabilities.SCREEN_EFFECTS;
        val old = new ClientLink("ready", "1.0.0", 1, basic);
        val both = new ClientLink("ready", "dev", 1, basic | ClientCapabilities.SKY_RENDER);
        assertEquals(Set.of("weather", "overlay"), access.visible(effects, old, 0, ignored -> true).values().keySet());
        assertFalse(access.allows("sky", new ClientLink("ready", "dev", 1, ClientCapabilities.SKY_RENDER), 0, ignored -> true));
        assertTrue(access.allows("sky", both, 0, ignored -> false));
        assertFalse(access.allows("post", both, 0, ignored -> false));
        assertTrue(access.allows("post", both, 0, rule -> rule.id().equals("post")));
        assertFalse(post.contains("permission"));
    }

    @Test
    void rejectsBadFacesAndArbitraryShaderNames() {
        val faces = new NbtCompound();
        val sky = preset().putCompound("skybox", faces);
        assertThrows(IllegalArgumentException.class, () -> EnvironmentPreset.parse(sky));
        for (val face : List.of("east", "west", "north", "south", "up", "down")) faces.putString(face, "test:sky.png");
        for (val path : List.of("test:../bad.png", "test:/bad.png", "test:sub/file.js", "test:file.PNG", "x".repeat(257))) {
            faces.putString("up", path);
            assertThrows(IllegalArgumentException.class, () -> EnvironmentPreset.parse(sky));
        }
        val screen = new NbtCompound().putString("type", "screen").putString("shader", "custom:unsafe.fsh");
        assertThrows(IOException.class, () -> EnvironmentAccess.compile(new NbtCompound().putCompound("post", screen), PlayerAccessTest.COMPILER));
        for (val mode : ScreenShader.Mode.values()) {
            assertEquals(mode, ScreenShader.parse(screen.putString("shader", mode.name())).mode());
        }
        for (double value : new double[]{-1, 0, 2, Double.NaN}) {
            assertThrows(IllegalArgumentException.class, () -> ScreenShader.parse(screen.putDouble("intensity", value)));
        }
    }

    @Test
    void invalidEnvironmentBlocksEntireCatalogSwap() {
        for (val invalid : List.of(
            preset().putString("weather", "other"), preset().putString("weather", "inherit"),
            preset().putInt("time", 24000), preset().putDouble("time", 2.5),
            preset().putString("fog-color", "purple"), preset().putString("hide-clouds", "maybe"),
            preset().putDouble("fog-end", Double.NaN), preset().putDouble("fog-start", -1).putDouble("fog-end", 10),
            preset().putDouble("fog-start", 10).putDouble("fog-end", 10), preset().putDouble("fog-end", 513),
            preset().putInt("duration-ticks", 0), preset().putString("permission", ""), preset().putBoolean("permission", false))) {
            assertThrows(IOException.class, () -> EnvironmentAccess.compile(new NbtCompound().putCompound("test", invalid), PlayerAccessTest.COMPILER));
        }
    }
}
