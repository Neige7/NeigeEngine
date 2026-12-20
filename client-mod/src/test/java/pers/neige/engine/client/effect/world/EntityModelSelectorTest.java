package pers.neige.engine.client.effect.world;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;

import static org.junit.jupiter.api.Assertions.*;

class EntityModelSelectorTest {
    private record Mob(@NonNull String name, @NonNull String entityType, double health) implements EntityView {
        @Override public boolean hostile() { return entityType.equals("minecraft:husk"); }
        @Override public double maxHealth() { return 200; }
    }

    private static final @NonNull Mob HEALTHY = new Mob("守卫", "minecraft:husk", 200);
    private static final @NonNull Mob HURT = new Mob("守卫", "minecraft:husk", 99.5);

    private static @NonNull EntityModelSelector selector() throws IOException {
        val packet = NbtCompound.fromMap(Map.of(
            "model-entity-conditions", Map.of("guard.name", Map.of("names", List.of("守卫"))),
            "entity-models", Map.of(
                "guard", Map.of("model", "guardian", "priority", 10, "rule", "guard.name"),
                "hurt.z", Map.of("model", "z", "priority", 20, "rule", "guard.name && this",
                    "entity-condition", Map.of("health", "<: 100")),
                "hurt.a", Map.of("model", "a", "priority", 20, "rule", "guard.name && this",
                    "entity-condition", Map.of("entity-type", "minecraft:husk", "health", "<: 100")))));
        val wire = NbtCodec.decode(NbtCodec.encode(packet));
        val selector = new EntityModelSelector();
        selector.load(wire.getCompound("entity-models"), wire.getCompound("model-entity-conditions"));
        return selector;
    }

    private static @NonNull UUID target(int id) { return new UUID(0, id); }

    @Test
    void matchesSameNameIndependentlyAndReevaluatesDamageHealingAndRename() throws IOException {
        val selector = selector();
        assertEquals(3, selector.size());
        val first = selector.new Selection(32);
        first.offer(target(1), 1, 5, HEALTHY);
        first.offer(target(2), 2, 5, HURT);
        first.offer(target(3), 3, 5, new Mob("守卫", "minecraft:villager", 99.5));
        val initial = first.winners();
        assertEquals("guardian", initial.get(target(1)).rule().model());
        assertEquals("hurt.a", initial.get(target(2)).rule().id());
        assertEquals("hurt.z", initial.get(target(3)).rule().id());
        val second = selector.new Selection(32);
        second.offer(target(1), 1, 5, HURT);
        second.offer(target(2), 2, 5, new Mob("守卫", "minecraft:husk", 100));
        second.offer(target(3), 3, 5, new Mob("改名", "minecraft:villager", 99.5));
        val updated = second.winners();
        assertSame(initial.get(target(2)).rule(), updated.get(target(1)).rule());
        assertSame(initial.get(target(1)).rule(), updated.get(target(2)).rule());
        assertFalse(updated.containsKey(target(3)));
    }

    @Test
    void ranksAcrossAllSectionsByPriorityDistanceAndEntityIdWithFixedCapacity() throws IOException {
        val selector = selector();
        val ids = new ArrayList<Integer>();
        for (int i = 1; i <= 150; i++) ids.add(i);
        val expected = new ArrayList<>(List.of(target(150), target(149)));
        for (int i = 1; i <= 30; i++) expected.add(target(i));
        for (int pass = 0; pass < 2; pass++) {
            val selection = selector.new Selection(128);
            for (int id : ids) {
                double distance = id == 150 ? 64 * 64 : id == 149 ? 1 : 4;
                if (selection.competitive(id, distance)) {
                    selection.offer(target(id), id, distance, id == 150 ? HURT : HEALTHY);
                }
            }
            assertEquals(expected, List.copyOf(selection.winners().keySet()));
            Collections.reverse(ids);
        }
        val limited = selector.new Selection(1);
        assertFalse(limited.competitive(1, 64 * 64 + 0.01));
        limited.offer(target(1), 1, 2, HURT);
        assertFalse(limited.competitive(2, 2));
        assertTrue(limited.competitive(2, 1));
        limited.offer(target(2), 2, 1, HEALTHY);
        assertEquals(List.of(target(1)), List.copyOf(limited.winners().keySet()));
        assertFalse(selector.new Selection(0).competitive(3, 0));
    }

    @Test
    void failedResourceLeavesVanillaUntilRefreshAndNeverFallsThroughToAnotherModel() throws IOException {
        val selector = selector();
        selector.reject("a");
        val broken = selector.new Selection(2);
        broken.offer(target(1), 1, 2, HURT);
        broken.offer(target(2), 2, 3, HEALTHY);
        assertEquals(List.of(target(2)), List.copyOf(broken.winners().keySet()));
        selector.refresh();
        val restored = selector.new Selection(2);
        restored.offer(target(1), 1, 2, HURT);
        assertEquals("a", restored.winners().get(target(1)).rule().model());
        assertTrue(selector.due());
        for (int i = 0; i < 3; i++) assertFalse(selector.due());
        assertTrue(selector.due());
        selector.load(null, null);
        assertFalse(selector.due());
        assertEquals(0, selector.size());
    }

    @Test
    void invalidReferencesNeverBecomeMatchesAndInvalidPacketsDoNotRetainOldRules() {
        val selector = new EntityModelSelector();
        val rules = NbtCompound.fromMap(Map.of(
            "ok", Map.of("model", "guardian", "entity-condition", Map.of("category", "monster")),
            "missing", Map.of("model", "bad", "rule", "!absent"),
            "invalid", Map.of("model", "bad", "entity-condition", Map.of("health", ">=: NaN")),
            "disabled", Map.of("model", "bad", "enabled", false, "entity-condition", Map.of("category", "monster")),
            "type", Map.of("model", 42, "entity-condition", Map.of("category", "monster")),
            "too-high", Map.of("model", "bad", "priority", 1025, "entity-condition", Map.of("category", "monster"))));
        selector.load(rules, null);
        assertEquals(1, selector.size());
        val selection = selector.new Selection(1);
        selection.offer(target(1), 1, 0, HEALTHY);
        assertEquals("ok", selection.winners().get(target(1)).rule().id());
        val oversized = new NbtCompound();
        for (int i = 0; i < 129; i++) oversized.putCompound("test-" + i, rules.getCompound("ok"));
        assertThrows(IllegalArgumentException.class, () -> selector.load(oversized, null));
        assertEquals(0, selector.size());
    }
}
