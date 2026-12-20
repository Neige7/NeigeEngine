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
        return new NbtCompound().putCompound("guardian", new NbtCompound().putString("type", "model")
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
