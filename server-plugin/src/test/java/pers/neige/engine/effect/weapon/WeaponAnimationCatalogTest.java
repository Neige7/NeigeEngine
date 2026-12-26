package pers.neige.engine.effect.weapon;

import static org.junit.jupiter.api.Assertions.*;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;

class WeaponAnimationCatalogTest {
    private static @NonNull NbtCompound presets() {
        val layer = new NbtCompound().putCompound("state-clips", new NbtCompound().putString("idle", "stand"));
        return new NbtCompound()
            .putCompound("blade", new NbtCompound().putString("type", "trail").putString("locator", "tip"))
            .putCompound("arrow", new NbtCompound().putString("type", "trail"))
            .putCompound("guardian", new NbtCompound().putString("type", "model")
            .putCompound("state-clips", new NbtCompound().putString("idle", "spin"))
            .putCompound("animation-layers", new NbtCompound().putCompound("ring", layer)));
    }

    private static @NonNull MemoryConfiguration config() {
        val config = new MemoryConfiguration();
        config.set("disabled.enabled", false);
        config.set("weapon.model", "guardian");
        config.set("weapon.attack", "slash");
        config.set("weapon.item-condition.components.minecraft:custom_data`tier", "rare");
        config.set("weapon.rule", "this");
        return config;
    }

    private static @NonNull NbtCompound packet(@NonNull WeaponAnimationCatalog catalog, int flags) throws IOException {
        val reply = new NbtCompound();
        catalog.writeTo(reply, new ClientLink("ready", "", 0, flags));
        return NbtCodec.decode(NbtCodec.encode(reply));
    }

    private static @NonNull MemoryConfiguration phases() {
        val config = config();
        config.set("weapon.strike", "slash-once");
        config.set("weapon.strike-trail", "blade");
        config.set("bow.model", "guardian");
        config.set("bow.hand", "off-hand");
        config.set("bow.item-condition.material", "BOW");
        config.set("bow.priority", 10);
        config.set("bow.charge", "draw");
        config.set("bow.release", "shoot");
        config.set("bow.projectile-trail", "arrow");
        return config;
    }

    @Test
    void separatesOneShotActionsFromRedirectsAndRequiresTheNegotiatedCapabilities() throws IOException {
        val catalog = WeaponAnimationCatalog.load(phases(), Map.of(), presets());
        val full = ClientCapabilities.SUPPORTED;
        val extra = ClientCapabilities.PLAYER_WEAPON_ACTIONS;
        val legacy = packet(catalog, full);
        assertFalse(legacy.contains("weapon-actions"));
        val redirects = legacy.getCompound("weapon-animations");
        assertEquals(List.of("weapon"), List.copyOf(redirects.values().keySet()));
        assertEquals("slash", redirects.getCompound("weapon").getString("attack", ""));
        assertFalse(redirects.getCompound("weapon").contains("strike"));
        assertFalse(redirects.getCompound("weapon").contains("strike-trail"));

        val reply = new NbtCompound();
        catalog.writeTo(reply, new ClientLink("ready", "", 0, full), extra);
        val packet = NbtCodec.decode(NbtCodec.encode(reply));
        val actions = packet.getCompound("weapon-actions");
        assertEquals(List.of("bow", "weapon"), List.copyOf(actions.values().keySet()));
        val bow = actions.getCompound("bow");
        assertEquals("off", bow.getString("hand", ""));
        assertEquals("draw", bow.getString("charge", ""));
        assertEquals("shoot", bow.getString("release", ""));
        assertEquals("arrow", bow.getString("projectile-trail", ""));
        assertEquals("BOW", bow.getCompound("item-condition").getString("material", ""));
        val weapon = actions.getCompound("weapon");
        assertEquals("slash-once", weapon.getString("strike", ""));
        assertEquals("blade", weapon.getString("strike-trail", ""));
        assertEquals("this", weapon.getString("rule", ""));
        assertFalse(weapon.contains("attack"));
        assertTrue(packet.contains("weapon-animations"));

        for (val flag : List.of(ClientCapabilities.ENTITY_MODEL, ClientCapabilities.WEAPON_ANIMATIONS,
                ClientCapabilities.ITEM_RULES, ClientCapabilities.ITEM_COMPONENTS)) {
            val partial = new NbtCompound();
            catalog.writeTo(partial, new ClientLink("ready", "", 0, full & ~flag), extra);
            assertFalse(partial.contains("weapon-actions"));
        }
        assertFalse(WeaponAnimationCatalog.supportsActions(new ClientLink("waiting", "", 0, full), extra));
        assertFalse(WeaponAnimationCatalog.supportsActions(new ClientLink("ready", "", 0, full),
            ClientCapabilities.PLAYER_CONTROLLERS));
    }

    @Test
    void filtersOnlyRequiredLiteralMaterialsAndKeepsReleaseOnlyAndComplexRules() throws IOException {
        val config = phases();
        config.set("weapon.attack", null);
        val effects = presets();
        effects.getCompound("guardian").remove("state-clips");
        config.set("bow.charge", null);
        val catalog = WeaponAnimationCatalog.load(config, Map.of(), effects);
        assertTrue(catalog.phases());
        assertTrue(catalog.accepts("minecraft:bow"));
        assertFalse(catalog.accepts("minecraft:crossbow"));
        assertTrue(catalog.all().values().isEmpty());
        config.set("bow.rule", "!this");
        assertTrue(WeaponAnimationCatalog.load(config, Map.of(), effects).accepts("minecraft:trident"));
        config.set("bow.rule", "this");
        config.set("bow.item-condition.material", "ends-with:BOW");
        assertTrue(WeaponAnimationCatalog.load(config, Map.of(), effects).accepts("minecraft:crossbow"));
        config.set("bow.enabled", false);
        val strikeOnly = WeaponAnimationCatalog.load(config, Map.of(), effects);
        assertFalse(strikeOnly.phases());
        assertTrue(strikeOnly.actions().contains("weapon"));
        assertFalse(WeaponAnimationCatalog.EMPTY.phases());
        assertFalse(WeaponAnimationCatalog.load(config(), Map.of(), presets()).phases());
    }

    @Test
    void rejectsInvalidClipsAndMismatchedTrails() {
        Map.of("weapon.bone", "ring", "bow.bone", "ring", "weapon.strike", " ",
            "bow.charge", "a".repeat(129), "bow.release", false, "weapon.strike-trail", "arrow",
            "bow.projectile-trail", "blade").forEach((key, value) -> {
            val config = phases();
            config.set(key, value);
            assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config, Map.of(), presets()), key);
        });
        for (val key : List.of("weapon.strike-trail", "bow.projectile-trail")) {
            for (val invalid : List.of("guardian", "unknown", " ", true)) {
                val config = phases();
                config.set(key, invalid);
                assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config, Map.of(), presets()), key);
            }
        }
        for (val key : List.of("weapon.strike", "bow.release")) {
            val config = phases();
            config.set(key, null);
            assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config, Map.of(), presets()), key);
        }
        val effects = presets();
        effects.getCompound("blade").putString("locator", " ");
        assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(phases(), Map.of(), effects));
        effects.getCompound("blade").putInt("locator", 2);
        assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(phases(), Map.of(), effects));
    }

    @Test
    void sendsOnlySupportedDefinitionsInStablePriorityOrder() throws IOException {
        val config = config();
        for (val id : List.of("first", "second")) {
            config.set(id + ".model", "guardian");
            config.set(id + ".priority", 7);
            config.set(id + ".hand", "off-hand");
            config.set(id + ".item-condition.material", "SHIELD");
            config.set(id + ".use", "guard");
        }
        config.set("first.bone", "ring");
        val catalog = WeaponAnimationCatalog.load(config, Map.of(), presets());
        val full = ClientCapabilities.SUPPORTED;
        val all = packet(catalog, full).getCompound("weapon-animations");
        assertEquals(List.of("first", "second", "weapon"), List.copyOf(all.values().keySet()));
        assertEquals("off", all.getCompound("first").getString("hand", ""));
        assertEquals("this", all.getCompound("weapon").getString("rule", ""));
        assertEquals("rare", all.getCompound("weapon").getCompound("item-condition")
            .getCompound("components").getString("minecraft:custom_data`tier", ""));
        val basic = packet(catalog, full & ~ClientCapabilities.ANIMATION_LAYERS).getCompound("weapon-animations");
        assertEquals(List.of("second", "weapon"), List.copyOf(basic.values().keySet()));
        for (val feature : List.of(ClientCapabilities.WEAPON_ANIMATIONS, ClientCapabilities.ENTITY_MODEL,
                ClientCapabilities.ITEM_RULES, ClientCapabilities.ITEM_COMPONENTS)) {
            assertFalse(packet(catalog, full & ~feature).contains("weapon-animations"));
        }
        assertFalse(packet(WeaponAnimationCatalog.EMPTY, full).contains("weapon-animations"));
    }

    @Test
    void rejectsBrokenReferencesAndInvalidSelectorsAtReload() {
        val errors = Map.of("model", "missing", "bone", "missing", "hand", "right", "enabled", "yes",
            "priority", 1.5, "rule", "!missing", "attack", " ", "use", 42, "item-condition", "stone", "typo", true);
        errors.forEach((key, value) -> {
            val config = config();
            config.set("weapon." + key, value);
            assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config, Map.of(), presets()), key);
        });
        val config = config();
        config.set("weapon.attack", null);
        assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config, Map.of(), presets()));
        val effects = presets();
        effects.getCompound("guardian").remove("state-clips");
        assertThrows(IOException.class, () -> WeaponAnimationCatalog.load(config(), Map.of(), effects));
    }
}
