package pers.neige.engine.effect;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.catalog.EnvironmentAccess;
import pers.neige.engine.effect.map.MapPolicy;
import pers.neige.engine.effect.voice.VoiceChannel;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

public class PlayerAccessTest {
    public static final @NonNull PlayerAccess.Compiler COMPILER = expression -> context -> expression.equals("true");

    @Test
    void legacyNodesAreCompiledOnceAndCombinedWithTheOriginalScript() throws IOException {
        val expressions = new ArrayList<String>();
        val access = PlayerAccess.load("weaponId", "sword", "true", "test.locked", source -> {
            expressions.add(source);
            return context -> source.equals("true");
        });
        assertEquals(List.of("perm('test.locked')", "true"), expressions);
        assertFalse(access.check().test(null));
        assertFalse(access.check().test(null));
        assertEquals(2, expressions.size());
        val other = PlayerAccess.load("mapId", "town", "false", "test.granted",
            source -> context -> source.equals("perm('test.granted')"));
        assertFalse(other.check().test(null));
        assertNull(PlayerAccess.load("weaponId", "sword", null, "", COMPILER));
        assertNull(PlayerAccess.load("mapId", "town", null, "", COMPILER));
    }

    @Test
    void malformedAndMissingConditionsCannotTurnIntoOpenChannels() {
        for (val field : List.of("voiceGroupId", "mapId", "effectId", "weaponId")) {
            for (val bad : List.of("", " ", false, 0, List.of("true"))) {
                assertThrows(IOException.class, () -> PlayerAccess.load(field, "test", bad, null, COMPILER));
            }
            for (val bad : List.of(false, 0, "invalid'node", "a b", List.of("test"))) {
                assertThrows(IOException.class, () -> PlayerAccess.load(field, "test", "true", bad, COMPILER));
            }
            assertThrows(IOException.class, () -> PlayerAccess.load(field, "test", "bad", null,
                source -> { throw new IllegalArgumentException(); }));
        }
        assertThrows(IOException.class, () -> PlayerAccess.load("voiceGroupId", "test", null, null, COMPILER));
        assertThrows(IOException.class, () -> PlayerAccess.load("voiceGroupId", "test", "true", "", COMPILER));
    }

    @Test
    void explicitNullIsNotAnOmittedPlayerCondition(@TempDir @NonNull Path root) throws IOException {
        val maps = Files.createDirectory(root.resolve("maps")).resolve("town.yml");
        Files.writeString(maps, "# 测试地图。\ntown:\n  # 启用地图。\n  enabled: true\n  # 条件漏填。\n  condition:\n");
        assertThrows(IOException.class, () -> MapPolicy.load(root, COMPILER));
        Files.writeString(maps, "# 测试地图。\ntown:\n  # 禁用地图。\n  enabled: false\n  # 条件漏填。\n  condition:\n");
        assertTrue(MapPolicy.load(root, COMPILER).isEmpty());
        Files.writeString(maps, "# 公开地图。\ntown:\n  # 启用地图。\n  enabled: true\n");
        assertNull(MapPolicy.load(root, COMPILER).getFirst().condition());
        val old = Files.createDirectory(root.resolve("screen-effects")).resolve("test.yml");
        Files.writeString(old, "# 测试屏幕。\ncurtain:\n  # 条件漏填。\n  condition: null\n");
        assertThrows(IOException.class, () -> EnvironmentAccess.compile(EffectManager.publicData(
            ConfigFolder.loadPresets(root)), COMPILER));
    }

    @Test
    void yamlNullPermissionsFollowLegacyBlankRules(@TempDir @NonNull Path root) throws IOException {
        val settings = new MemoryConfiguration();
        settings.set("voice.enabled", true);
        val yaml = "# 测试玩家资格。\ntest:\n  # 启用。\n  enabled: true\n  # 权限留空。\n  permission: ~\n";
        Files.writeString(Files.createDirectory(root.resolve("maps")).resolve("test.yml"), yaml);
        assertNull(MapPolicy.load(root, COMPILER).getFirst().condition());
        Files.writeString(Files.createDirectory(root.resolve("voice-groups")).resolve("test.yml"),
            yaml + "  # 新条件不应放宽旧限制。\n  condition: \"true\"\n");
        assertThrows(IOException.class, () -> VoiceChannel.load(settings, ConfigFolder.VOICE_GROUPS.load(root), COMPILER));
        Files.writeString(Files.createDirectory(root.resolve("screen-effects")).resolve("test.yml"), yaml);
        assertThrows(IOException.class, () -> EnvironmentAccess.compile(EffectManager.publicData(
            ConfigFolder.loadPresets(root)), COMPILER));
    }

    @Test
    void mapsAndGroupsKeepScriptsOnTheServer() throws IOException {
        val config = new MemoryConfiguration();
        config.set("test.enabled", true);
        config.set("test.condition", "false");
        val policy = MapPolicy.load(config, COMPILER).getFirst();
        assertFalse(policy.allows("world", rule -> rule.check().test(null)));
        assertFalse(policy.data().contains("condition"));
        val settings = new MemoryConfiguration();
        settings.set("voice.enabled", true);
        config.set("open.condition", "true");
        val channel = VoiceChannel.load(settings, config, COMPILER);
        val result = channel.visible(rule -> rule.check().test(null));
        assertEquals(1, result.values().size());
        assertTrue(result.getBoolean("open", false));
    }

    @Test
    void environmentAndScreenStripBothFieldsAndPreserveCapabilities() throws IOException {
        val presets = new NbtCompound();
        for (val type : List.of("environment", "screen")) {
            presets.putCompound(type, new NbtCompound().putString("type", type).putString("weather", "snow")
                .putString("permission", "test.disabled").putString("condition", "true"));
        }
        val access = EnvironmentAccess.compile(presets, COMPILER);
        for (val entry : access.rules().entrySet()) {
            val data = presets.getCompound(entry.getKey());
            assertFalse(data.contains("permission") || data.contains("condition"));
            assertFalse(entry.getValue().condition().check().test(null));
            assertTrue(entry.getValue().features() != 0);
        }
        assertEquals(2, access.rules().size());
    }
}
