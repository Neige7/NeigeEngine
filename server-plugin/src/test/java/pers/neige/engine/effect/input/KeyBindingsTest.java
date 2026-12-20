package pers.neige.engine.effect.input;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.weapon.WeaponRules;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import static org.junit.jupiter.api.Assertions.*;

class KeyBindingsTest {
    private final @NonNull Map<String, String> codes = new HashMap<>();

    private @NonNull NbtCompound compile(@NonNull String id, @NonNull Map<String, ?> fields) throws IOException {
        return KeyBindings.compile(id, new MemoryConfiguration().createSection(id, fields), codes);
    }

    @Test void oldClientsSeeOnlyOriginalKeyboardBindings() throws IOException {
        val keys = new NbtCompound()
            .putCompound("fixed", compile("fixed", Map.of("key", "key.keyboard.k", "modifiers", List.of("shift"))))
            .putCompound("mouse", compile("mouse", Map.of("key", "key.mouse.left", "condition", "hidden")))
            .putCompound("chord", compile("chord", Map.of("key", "key.keyboard.k", "chord", List.of("key.keyboard.g"))))
            .putCompound("double", compile("double", Map.of("sequence", List.of("key.mouse.8", "key.mouse.8"))));
        val all = KeyBindings.visible(keys, new ClientLink("ready", "", 0, ClientCapabilities.KEY_SEQUENCES));
        val legacy = new ClientLink("ready", "", 0, ClientCapabilities.KEYS | ClientCapabilities.REMAP);
        assertSame(keys, all);
        assertEquals(keys, NbtCodec.decode(NbtCodec.encode(all)));
        assertEquals(12, all.getCompound("double").getInt("sequence-ticks", -1));
        assertFalse(all.getCompound("mouse").contains("condition"));
        assertEquals(Set.of("fixed"), KeyBindings.visible(keys, legacy).values().keySet());
        assertEquals(1, keys.getCompound("fixed").getInt("modifiers", 0));
        assertFalse(KeyBindings.supported(keys.getCompound("chord"), legacy));
    }

    @Test void invalidDeclarationsCannotDegradeToSingles() {
        val k = "key.keyboard.k";
        for (val fields : List.<Map<String, ?>>of(
            Map.of("key", "key.mouse.9"), Map.of("key", "key.keyboard.bogus"),
            Map.of("key", k, "chord", List.of(k)), Map.of("key", k, "chord", List.of()),
            Map.of("key", k, "chord", List.of("key.mouse.left", "key.mouse.left")),
            Map.of("key", k, "sequence", List.of(k, k)), Map.of("key", k, "sequence-ticks", 9),
            Map.of("sequence", List.of(k)), Map.of("sequence", java.util.Collections.nCopies(17, k)),
            Map.of("sequence", List.of(k, k), "sequence-ticks", "10"),
            Map.of("sequence", List.of(k, k), "sequence-ticks", 0),
            Map.of("sequence", List.of(k, k), "sequence-ticks", 1201),
            Map.of("sequence", List.of(k, 5)), Map.of("sequence", k))) {
            assertThrows(IOException.class, () -> compile("bad", fields), fields.toString());
        }
    }

    @Test void duplicateChordsIgnoreOrderingAndSequenceTiming() throws IOException {
        val chord = List.of("key.keyboard.p", "key.mouse.middle");
        compile("one", Map.of("key", "key.mouse.right", "chord", chord));
        assertThrows(IOException.class, () -> compile("two", Map.of("key", "key.mouse.right", "chord", chord.reversed())));
        compile("forward", Map.of("sequence", chord));
        compile("reverse", Map.of("sequence", chord.reversed()));
        assertThrows(IOException.class, () -> compile("late", Map.of("sequence", chord, "sequence-ticks", 30)));
    }

    @Test void malformedEnabledRejectsWholeFolderBeforeBukkitDefaultsToTrue(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("keys"));
        val good = Files.writeString(folder.resolve("a.yml"), "old:\n  key: key.keyboard.a\n");
        val previous = ConfigFolder.KEYS.load(root);
        Files.writeString(good, "old:\n  key: key.keyboard.b\n");
        val bad = folder.resolve("b.yml");
        for (val invalid : List.of("'false'", "\"true\"", "''", "", "null", "0", "1", "[]")) {
            Files.writeString(bad, "probe:\n  key: key.keyboard.u\n  enabled: " + invalid + "\n");
            val error = assertThrows(IOException.class, () -> ConfigFolder.KEYS.load(root), invalid);
            assertTrue(error.getMessage().contains("b.yml") && error.getMessage().contains("probe")
                && error.getMessage().contains("enabled"), error.getMessage());
        }
        assertEquals("key.keyboard.a", previous.getConfigurationSection("old").getString("key"));
        assertFalse(previous.contains("probe"));
    }

    @Test void enabledAcceptsBooleansAndDefaultsOnlyWhenAbsent(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("keys")).resolve("valid.yml");
        Files.writeString(file, """
            active: {enabled: true, key: key.keyboard.u}
            disabled: {enabled: false, key: key.keyboard.v}
            defaulted: {key: key.keyboard.w}
            """);
        val bindings = ConfigFolder.KEYS.load(root);
        assertTrue(bindings.getConfigurationSection("active").getBoolean("enabled", false));
        assertFalse(bindings.getConfigurationSection("disabled").getBoolean("enabled", true));
        assertFalse(bindings.getConfigurationSection("defaulted").contains("enabled"));
        assertTrue(bindings.getConfigurationSection("defaulted").getBoolean("enabled", true));
        assertEquals(List.of("active", "defaulted"), List.copyOf(KeyBindings.enabled(bindings)));
    }

    @Test void dottedIdsCannotReenableTheirDisabledPrefix(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("keys")).resolve("disabled.yml");
        val parent = "combat: {enabled: false, key: key.keyboard.x}\n";
        val child = "combat.enabled: {enabled: false, key: key.keyboard.w}\n";
        for (val yaml : List.of(parent + child, child + parent)) {
            Files.writeString(file, yaml);
            val bindings = ConfigFolder.KEYS.load(root);
            assertFalse(bindings.getConfigurationSection("combat").getBoolean("enabled", true));
            assertEquals(Set.of("combat", "combat.enabled"), bindings.getKeys(false));
            assertFalse(bindings.getConfigurationSection("combat.enabled").getBoolean("enabled", true));
            assertTrue(KeyBindings.enabled(bindings).isEmpty());
        }
    }

    @Test void dottedSiblingsCompileSeparatelyWithNestedActions(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("keys"));
        Files.writeString(folder.resolve("one.yml"), """
            combat.one:
              key: key.keyboard.k
              actions:
                server:
                  press: 'tell: one'
                client:
                  release: 'stop-effect: focus'
            """);
        Files.writeString(folder.resolve("two.yml"), """
            combat.two:
              key: key.mouse.4
              actions.server.press: 'tell: two'
            """);
        val bindings = ConfigFolder.KEYS.load(root);
        assertEquals(Set.of("combat.one", "combat.two"), bindings.getKeys(false));
        val one = bindings.getConfigurationSection("combat.one");
        val two = bindings.getConfigurationSection("combat.two");
        assertEquals("tell: one", one.get("actions.server.press"));
        assertEquals("stop-effect: focus", one.getConfigurationSection("actions.client").get("release"));
        assertEquals("tell: two", two.get("actions.server.press"));
        assertFalse(two.contains("actions.client"));
        val keys = new NbtCompound()
            .putCompound("combat.one", KeyBindings.compile("combat.one", one, codes))
            .putCompound("combat.two", KeyBindings.compile("combat.two", two, codes));
        assertEquals("key.keyboard.k", keys.getCompound("combat.one").getString("key", ""));
        assertEquals("key.mouse.4", keys.getCompound("combat.two").getString("key", ""));
        val legacy = new ClientLink("ready", "", 0, ClientCapabilities.KEYS);
        assertEquals(Set.of("combat.one"), KeyBindings.visible(keys, legacy).values().keySet());
    }

    @Test void weaponInputsUseOnlyExactEnabledIds(@TempDir @NonNull Path root) throws IOException {
        val folder = Files.createDirectory(root.resolve("keys"));
        Files.writeString(folder.resolve("a.yml"), """
            combat: {enabled: false}
            combat.one: {key: key.keyboard.u}
            combat.two: {enabled: false}
            combat.enabled: {key: key.keyboard.y}
            """);
        val entries = ConfigFolder.KEYS.load(root);
        val ids = KeyBindings.enabled(entries);
        assertEquals(List.of("combat.one", "combat.enabled"), List.copyOf(ids));
        assertTrue(WeaponRules.validInput("key:combat.one:press", ids));
        assertTrue(WeaponRules.validInput("key:combat.enabled:short", ids));
        assertFalse(WeaponRules.validInput("key:combat:press", ids));
        assertFalse(WeaponRules.validInput("key:combat.two:short", ids));
        Files.writeString(folder.resolve("b.yml"), "combat.one: {enabled: false}\n");
        val error = assertThrows(IOException.class, () -> ConfigFolder.KEYS.load(root));
        assertTrue(error.getMessage().contains("combat.one") && error.getMessage().contains("a.yml")
            && error.getMessage().contains("b.yml"), error.getMessage());
        assertEquals(ids, KeyBindings.enabled(entries));
    }

    @Test void invalidIdsAndEnablePathCollisionsCannotHideKeys(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("keys")).resolve("bad.yml");
        for (val yaml : List.of("null: {enabled: false}", "\"combat\\0enabled\": {enabled: false}",
                "combat.one: {key: key.keyboard.x, enabled: false, enabled.other: true}")) {
            Files.writeString(file, yaml);
            val error = assertThrows(IOException.class, () -> ConfigFolder.KEYS.load(root), yaml);
            assertTrue(error.getMessage().contains("bad.yml"), error.getMessage());
        }
    }

    @Test void explicitEmptyYamlFieldsAreRejected(@TempDir @NonNull Path root) throws IOException {
        val file = Files.createDirectory(root.resolve("keys")).resolve("bad.yml");
        for (val field : List.of("modifiers", "sequence", "chord", "sequence-ticks")) {
            Files.writeString(file, "test:\n  key: key.keyboard.k\n  " + field + ":\n");
            assertThrows(IOException.class, () -> ConfigFolder.KEYS.load(root));
        }
    }
}
