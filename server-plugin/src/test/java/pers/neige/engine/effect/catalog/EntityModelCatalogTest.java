package pers.neige.engine.effect.catalog;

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
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.effect.weapon.WeaponAnimationCatalog;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.manager.EntityConditionCatalog;

class EntityModelCatalogTest {
    private record Mob(@NonNull String name, boolean hostile) implements EntityView {
        public @NonNull String name(boolean ignoreColor) { return ignoreColor ? name : "§6" + name; }
        public @NonNull String entityType() { return hostile ? "minecraft:zombie" : "minecraft:villager"; }
        public double health() { return 20; }
        public double maxHealth() { return 20; }
    }

    private static final int FULL = ClientCapabilities.SUPPORTED;
    private static final @NonNull NbtCompound PRESETS = NbtCompound.fromMap(Map.of(
        "guardian", Map.of("type", "model"), "sound", Map.of("type", "sound")));

    private static @NonNull NbtCompound packet(@NonNull EntityModelCatalog catalog, int flags) throws IOException {
        val reply = new NbtCompound();
        catalog.writeTo(reply, new ClientLink("ready", "", 0, flags));
        return NbtCodec.decode(NbtCodec.encode(reply));
    }

    @Test
    void installsDisabledExamplesAndPreservesExistingDirectories(@TempDir @NonNull Path root) throws IOException {
        val logger = Logger.getAnonymousLogger();
        ConfigFolder.installAll(root, logger);
        val entities = EntityConditionCatalog.load(ConfigFolder.ENTITY_CONDITIONS.load(root));
        val models = ConfigFolder.ENTITY_MODELS.load(root);
        val animations = ConfigFolder.WEAPON_ANIMATIONS.load(root);
        assertSame(EntityModelCatalog.EMPTY, EntityModelCatalog.load(models, entities, new NbtCompound()));
        assertSame(WeaponAnimationCatalog.EMPTY, WeaponAnimationCatalog.load(animations, Map.of(), new NbtCompound()));
        val effects = EffectManager.publicData(ConfigFolder.loadPresets(root));
        models.getConfigurationSection("guardian-demo").set("enabled", true);
        animations.getConfigurationSection("practice").set("enabled", true);
        val packet = packet(EntityModelCatalog.load(models, entities, effects), FULL);
        val rule = packet.getCompound("entity-models").getCompound("guardian-demo");
        assertEquals("guardian", rule.getString("model", ""));
        assertEquals(10, rule.getInt("priority", -1));
        val named = EntityCondition.readAll(packet.getCompound("model-entity-conditions"));
        assertEquals(Set.of("hostile-mob"), named.keySet());
        val guard = EntityRule.fromNbt(rule, named);
        assertTrue(guard.matches(new Mob("守卫", true)));
        assertFalse(guard.matches(new Mob("守卫", false)));
        assertFalse(guard.matches(new Mob("前门守卫", true)));
        assertTrue(WeaponAnimationCatalog.load(animations, Map.of(), effects).all().contains("practice"));
        for (val dir : List.of("entity-models", "weapon-animations")) {
            val file = Files.writeString(root.resolve(dir + "/example.yml"), "mine: {enabled: false}");
            ConfigFolder.installAll(root, logger);
            assertEquals("mine: {enabled: false}", Files.readString(file));
        }
    }

    @Test
    void onlyPublishesReferencedPredicatesToReadyCapableClients() throws IOException {
        val definitions = new MemoryConfiguration();
        definitions.set("enemy.entity-types", List.of("hostile"));
        definitions.set("strong.health", ">=: 15");
        definitions.set("unused.names", List.of("未引用"));
        val entities = EntityConditionCatalog.load(definitions);
        val config = new MemoryConfiguration();
        config.set("disabled.enabled", false);
        config.set("disabled.rule", "unused");
        config.set("boss.model", "guardian");
        config.set("boss.priority", 1024);
        config.set("boss.entity-condition.name", "starts: 守");
        config.set("boss.rule", "this && enemy && !strong");
        config.set("normal.model", "guardian");
        config.set("normal.rule", "enemy");
        val catalog = EntityModelCatalog.load(config, entities, PRESETS);
        val reply = packet(catalog, FULL & ~ClientCapabilities.HEALTH_GUI);
        assertEquals(Set.of("entity-models", "model-entity-conditions"), reply.values().keySet());
        val rules = reply.getCompound("entity-models");
        val named = EntityCondition.readAll(reply.getCompound("model-entity-conditions"));
        assertEquals(Set.of("enemy", "strong"), named.keySet());
        assertEquals(Set.of("boss", "normal"), rules.values().keySet());
        assertEquals(Set.of("model", "priority", "rule", "entity-condition"), rules.getCompound("boss").values().keySet());
        assertTrue(EntityRule.fromNbt(rules.getCompound("boss"), named).requiresAdvanced());
        assertEquals(0, rules.getCompound("normal").getInt("priority", -1));
        for (val feature : List.of(ClientCapabilities.ENTITY_MODEL, ClientCapabilities.ENTITY_MODELS_AUTO,
            ClientCapabilities.ENTITY_RULES, ClientCapabilities.ENTITY_PREDICATES)) {
            assertTrue(packet(catalog, FULL & ~feature).values().isEmpty());
        }
        val waiting = new NbtCompound();
        catalog.writeTo(waiting, new ClientLink("waiting", "", 0, FULL));
        assertTrue(waiting.values().isEmpty());
        assertTrue(packet(EntityModelCatalog.EMPTY, FULL).values().isEmpty());
    }

    @Test
    void refusesInvalidOrOversizedBatches() throws IOException {
        val entities = new EntityConditionCatalog(Map.of("known", EntityCondition.compile(Map.of("names", List.of("守卫")))));
        val config = new MemoryConfiguration();
        config.set("good.model", "guardian");
        config.set("good.rule", "known");
        val previous = EntityModelCatalog.load(config, entities, PRESETS);
        for (val invalid : List.of(Map.of("enabled", "false"), Map.of("priority", -1), Map.of("priority", 1025),
            Map.of("priority", 1.5), Map.of("model", "missing"), Map.of("model", "sound"), Map.of("rule", "this"),
            Map.of("rule", "known || missing"), Map.of("rule", "!missing"), Map.of("rule", true), Map.of("rule", ""),
            Map.of("entity-condition", "known"), Map.of("entity-condition", Map.of("typo", true)), Map.of("action", "private"))) {
            val bad = config.createSection("bad", Map.of("model", "guardian", "rule", "known"));
            invalid.forEach(bad::set);
            assertThrows(IOException.class, () -> EntityModelCatalog.load(config, entities, PRESETS), invalid.toString());
        }
        config.createSection("bad", Map.of("model", "guardian"));
        assertThrows(IOException.class, () -> EntityModelCatalog.load(config, entities, PRESETS));
        config.set("bad.rule", "known" + " ".repeat(128 * 1024));
        assertThrows(IOException.class, () -> EntityModelCatalog.load(config, entities, PRESETS));
        config.set("bad", null);
        for (int i = 1; i < 128; i++) config.createSection("model" + i, Map.of("model", "guardian", "rule", "known"));
        assertEquals(128, EntityModelCatalog.load(config, entities, PRESETS).rules().values().size());
        config.createSection("overflow", Map.of("model", "guardian", "rule", "known"));
        assertThrows(IOException.class, () -> EntityModelCatalog.load(config, entities, PRESETS));
        assertEquals(Set.of("good"), packet(previous, FULL).getCompound("entity-models").values().keySet());
    }
}
