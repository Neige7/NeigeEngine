package pers.neige.engine.effect.navigation;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.NavigationStyle;
import pers.neige.engine.config.ConfigFolder;

class NavigationCatalogTest {
    private static @NonNull NbtCompound load(@NonNull Path root) throws IOException {
        return NavigationCatalog.load(ConfigFolder.NAVIGATIONS.load(root), EffectManager.publicData(ConfigFolder.loadPresets(root)));
    }

    @Test
    void installsCallableDefaultsEvenWithoutModelsAndDoesNotOverwriteEdits(@TempDir @NonNull Path root) throws IOException {
        val logger = Logger.getAnonymousLogger();
        ConfigFolder.installAll(root, logger);
        val packet = NbtCodec.decode(NbtCodec.encode(load(root)));
        assertEquals(Set.of("compass", "trail", "guide"), packet.values().keySet());
        assertEquals(new NavigationStyle(true, false, false, null), NavigationStyle.read(packet.getCompound("compass")));
        assertEquals(new NavigationStyle(false, true, false, null), NavigationStyle.read(packet.getCompound("trail")));
        assertEquals(new NavigationStyle(true, true, true, null), NavigationStyle.read(packet.getCompound("guide")));
        Files.writeString(root.resolve("navigations/example.yml"), "edited: {arrow: true}");
        ConfigFolder.installAll(root, logger);
        assertEquals(Set.of("edited"), load(root).values().keySet());
    }

    @Test
    void preservesEmptyFoldersAndRejectsAFileInPlaceOfTheFolder(@TempDir @NonNull Path root) throws IOException {
        val logger = Logger.getAnonymousLogger();
        val folder = Files.createDirectory(root.resolve("navigations"));
        ConfigFolder.NAVIGATIONS.install(root, logger);
        assertTrue(load(root).values().isEmpty());
        Files.delete(folder);
        Files.writeString(folder, "not a folder");
        assertThrows(IOException.class, () -> ConfigFolder.NAVIGATIONS.install(root, logger));
        assertThrows(IOException.class, () -> load(root));
    }

    @Test
    void usesLiteralIdsAndOnlyModelsFromTheSameBatch(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("navigations"));
        Files.writeString(folder.resolve("base.yml"), "city: {ground-line: true}");
        val path = Files.createDirectory(folder.resolve("sub")).resolve("custom.yaml");
        Files.writeString(path, "city.route: {arrow: true, model: city}");
        val model = Files.createDirectory(root.resolve("models")).resolve("custom.yml");
        Files.writeString(model, "city: {geometry: arrow}");
        ConfigFolder.NAVIGATIONS.install(root, Logger.getAnonymousLogger());
        val previous = load(root);
        val packet = NbtCodec.decode(NbtCodec.encode(previous));
        assertEquals(Set.of("city", "city.route"), packet.values().keySet());
        assertEquals(new NavigationStyle(true, false, false, "city"), NavigationStyle.read(packet.getCompound("city.route")));
        Files.writeString(model, "");
        assertThrows(IOException.class, () -> load(root));
        Files.writeString(Files.createDirectory(root.resolve("sounds")).resolve("custom.yml"), "city: {}");
        assertThrows(IOException.class, () -> load(root));
        Files.writeString(path, "city: {arrow: true}");
        assertThrows(IOException.class, () -> load(root));
        assertEquals(packet, previous);
    }

    @Test
    void rejectsTheWholeFileForBadKeysTypesOrFieldCombinations(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("navigations")).resolve("styles.yml");
        for (val invalid : List.of("null: {arrow: true}", "'': {arrow: true}", "'bad id': {arrow: true}",
            "a".repeat(129) + ": {arrow: true}", "bad: null", "bad: {}", "good: {ground-line: true}",
            "bad: {arrow: false, ground-line: false}", "bad: {arrow: 'true'}", "bad: {arrow: true, ground-line: 1}",
            "bad: {arrow: true, ground-line: null}", "bad: {arrow: true, arrow: false, ground-line: true}",
            "bad: {ground-line: true, pointing: target}", "bad: {ground-line: true, model: city}",
            "bad: {arrow: true, pointing: null}", "bad: {arrow: true, pointing: Target}",
            "bad: {arrow: true, model: ' '}", "bad: {arrow: true, model: null}", "bad: {arrow: true, model: true}",
            "bad: {arrow: true, enabled: false}", "bad: {ground-line: true, other: null}", "bad: {arrow: true, extra: {}}",
            "bad: {\"\\0arrow\": true}")) {
            Files.writeString(file, "good: {arrow: true}\n" + invalid);
            assertThrows(IOException.class, () -> load(root), invalid);
        }
    }

    @Test
    void boundsBothCountAndEncodedBytes() throws IOException {
        val entries = new MemoryConfiguration();
        val large = new MemoryConfiguration();
        val model = "图".repeat(128);
        val presets = NbtCompound.fromMap(Map.of(model, Map.of("type", "model")));
        val arrow = Map.of("arrow", true, "model", model);
        for (int index = 0; index < 128; index++) {
            entries.createSection("n" + index, Map.of("arrow", true));
            large.createSection("n".repeat(77 - Integer.toString(index).length()) + index, arrow);
        }
        assertEquals(128, NavigationCatalog.load(entries, presets).values().size());
        entries.createSection("next", Map.of("ground-line", true));
        assertThrows(IOException.class, () -> NavigationCatalog.load(entries, presets));
        // 128 entries of 512 bytes plus the root terminator. Shortening one ID makes it fit exactly.
        assertTrue(assertThrows(IOException.class, () -> NavigationCatalog.load(large, presets)).getMessage().contains("64 KiB"));
        large.set("n".repeat(76) + "0", null);
        large.createSection("x".repeat(76), arrow);
        assertEquals(64 * 1024, NbtCodec.encode(NavigationCatalog.load(large, presets)).length);
    }
}
