package pers.neige.engine.manager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.logging.Logger;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.effect.ClientLink;

import static org.junit.jupiter.api.Assertions.*;

class EntityConditionExamplesTest {
    private final @NonNull Map<String, EntityRule> rules = new HashMap<>();

    private record Mob(@NonNull String entityType, @NonNull String name, @NonNull String color,
                       double health, double maxHealth) implements EntityView {
        @Override public @NonNull String name(boolean ignoreColor) { return ignoreColor ? name : color + name; }
        @Override public boolean hostile() {
            return !entityType.equals("minecraft:iron_golem") && !entityType.equals("minecraft:cow");
        }
    }

    @BeforeEach
    void loadBundledExamplesThroughHealthBarPacket(@TempDir @NonNull Path root) throws IOException {
        // Install /entity-conditions/example.yml and reference even the examples unused by the default bars.
        ConfigFolder.ENTITY_CONDITIONS.install(root, Logger.getAnonymousLogger());
        val definitions = ConfigFolder.ENTITY_CONDITIONS.load(root);
        val ids = Set.of("hostile-mob", "boss-types", "trial-captain", "patrol", "injured-guard");
        val bars = new MemoryConfiguration();
        for (val id : ids) bars.createSection(id, Map.of("type", "world", "rule", id));
        val catalog = HealthBarCatalog.load(bars, definitions, (id, section) -> new NbtCompound().putString("id", id));
        val packet = new NbtCompound();
        catalog.writeTo(packet, new ClientLink("ready", "", 0, ClientCapabilities.SUPPORTED));
        val payload = NbtCodec.decode(NbtCodec.encode(packet));
        val named = EntityCondition.readAll(payload.getCompound("entity-conditions"));
        assertEquals(ids, named.keySet());
        for (val id : ids) rules.put(id, EntityRule.fromNbt(payload.getCompound("health-bars").getCompound(id), named));
    }

    @Test
    void keepsBothDefaultListsUsableByOlderClients() {
        val hostile = rules.get("hostile-mob");
        val bosses = rules.get("boss-types");
        assertNotNull(hostile.legacy());
        assertNotNull(bosses.legacy());
        val husk = new Mob("minecraft:husk", "", "", 20, 20);
        assertTrue(hostile.matches(husk));
        assertFalse(hostile.matches(new Mob("minecraft:cow", "", "", 10, 10)));
        assertFalse(bosses.matches(husk));
        for (val type : Set.of("minecraft:wither", "minecraft:ender_dragon", "minecraft:warden")) {
            assertTrue(bosses.matches(new Mob(type, "", "", 200, 200)));
        }
    }

    @Test
    void trialCaptainRequiresRedNameCorrectTypeAndHalfOpenHealthRange() {
        val rule = rules.get("trial-captain");
        assertTrue(rule.requiresAdvanced());
        assertTrue(rule.matches(new Mob("minecraft:husk", "试炼首领", "§c", 100, 200)));
        assertTrue(rule.matches(new Mob("minecraft:zombie", "试炼一号首领", "§c", 199.5, 200)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "试炼首领", "§c", 99.5, 200)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "试炼首领", "§c", 200, 200)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "试炼首领", "§c", 100, 201)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "试炼首领", "§6", 100, 200)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "试炼幻影首领", "§c", 100, 200)));
        assertFalse(rule.matches(new Mob("minecraft:blaze", "试炼首领", "§c", 100, 200)));
    }

    @Test
    void patrolIgnoresColorButRequiresLiteralAmpersandAndBothNumericGroups() {
        val rule = rules.get("patrol");
        assertTrue(rule.requiresAdvanced());
        assertTrue(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§6", 10, 20)));
        assertTrue(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§c", 90.5, 100)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§6", 10.5, 20)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§6", 90, 100)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§6", 10, 21)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A&B", "§6", 10, 99)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻兵 A§B", "§6", 10, 20)));
        assertFalse(rule.matches(new Mob("minecraft:zombie", "巡逻训练 A&B", "§6", 10, 20)));
    }

    @Test
    void injuredGuardUsesUnformattedNamesAndInclusiveLegacyBounds() {
        val rule = rules.get("injured-guard");
        assertFalse(rule.requiresAdvanced());
        assertNull(rule.legacy());
        assertTrue(rule.matches(new Mob("minecraft:iron_golem", "后门守卫", "§6", 0.5, 100)));
        assertTrue(rule.matches(new Mob("minecraft:husk", "前门守卫", "§c", 10, 20)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "前门守卫", "§c", 0.49, 20)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "前门守卫", "§c", 10.5, 20)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "前门守卫", "§c", 10, 19)));
        assertFalse(rule.matches(new Mob("minecraft:cow", "前门守卫", "§c", 10, 20)));
        assertFalse(rule.matches(new Mob("minecraft:husk", "前门守卫长", "§c", 10, 20)));
    }
}
