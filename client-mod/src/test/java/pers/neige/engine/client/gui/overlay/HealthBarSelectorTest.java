package pers.neige.engine.client.gui.overlay;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.entity.ClientEntityView;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.common.nbt.NbtCompound;

class HealthBarSelectorTest {
    @Test
    void lateTargetsWinByPriorityThenDistanceThenEntityIdInEitherScanOrder() {
        for (boolean reverse : List.of(false, true)) {
            val selection = new HealthBarSelector.Selection<Integer, String>();
            for (int i = 0; i < 205; i++) {
                int id = reverse ? 204 - i : i;
                boolean hud = id == 0 || id >= 202;
                int priority = id == 200 || id == 0 ? 2 : 1;
                double distance = switch (id) {
                    case 0, 200 -> 300;
                    case 201, 202, 203 -> 1;
                    case 204 -> 0;
                    default -> id + 10;
                };
                if (selection.competitive(id, distance, 2, 2)) {
                    selection.offer(id, hud ? "boss" : "mob", id, priority, distance, hud);
                }
            }
            val winners = selection.winners();
            assertEquals(List.of(200, 201, 1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 0), List.copyOf(winners.keySet()));
            assertEquals("boss", winners.get(0).rule());
            assertEquals(200, winners.get(200).target());
        }
    }

    @Test
    void nearestBossAfterNinetySixMobsAndWorldTiesAreIndependent() {
        val selection = new HealthBarSelector.Selection<Integer, String>();
        selection.offer(105, "boss", 105, 5, 30, true);
        for (int id = 100; id > 0; id--) selection.offer(id, "mob", id, 1, 10, false);
        assertFalse(selection.competitive(106, 40, 1, 5));
        assertFalse(selection.competitive(106, 10, 1, -1));
        assertTrue(selection.competitive(106, 40, 2, 5));
        assertTrue(selection.competitive(106, 15, 1, 5));
        selection.offer(106, "later", 106, 5, 15, true);
        selection.offer(103, "nearest", 103, 5, 15, true);
        selection.offer(104, "tie", 104, 5, 15, true);
        val winners = selection.winners();
        assertEquals(List.of(1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12, 103), List.copyOf(winners.keySet()));
        assertEquals("nearest", winners.get(103).rule());
        assertTrue(new HealthBarSelector.Selection<Integer, String>().winners().isEmpty());
    }

    private static final class Target implements EntityView {
        int names, types, categories, current, maximum;
        double hp = 6;

        @Override public @NonNull String name() { names++; return "首领"; }
        @Override public @NonNull String entityType() { types++; return "minecraft:zombie"; }
        @Override public boolean hostile() { categories++; return true; }
        @Override public double health() { current++; return hp; }
        @Override public double maxHealth() { maximum++; return 20; }

        @NonNull List<Integer> reads() { return List.of(names, types, categories, current, maximum); }
    }

    @Test
    void sharesFieldsAcrossCandidatesOnlyWithinOneSelection() {
        val named = HealthBarSelector.conditions(NbtCompound.fromMap(Map.of(
            "undead", Map.of("entity-types", List.of("minecraft:zombie")),
            "boss", Map.of("names", List.of("首领")),
            "enemy", Map.of("entity-types", List.of("hostile")),
            "limit", Map.of("max-health", Map.of("min", 20.0, "max", 20.0)))));
        val raw = NbtCompound.fromMap(Map.of("entity-condition", Map.of("health", Map.of("min", 6, "max", 6))));
        val expression = "this && undead && enemy && limit && boss";
        val first = HealthBarSelector.compile(raw.putString("rule", expression + " && !boss"), named);
        val second = HealthBarSelector.compile(raw.putString("rule", expression), named);
        val target = new Target();
        val view = new ClientEntityView(target);
        assertFalse(first.test(view));
        assertTrue(second.test(view));
        assertEquals(List.of(1, 1, 1, 1, 1), target.reads());
        target.hp = 5;
        assertFalse(second.test(new ClientEntityView(target)));
        assertEquals(List.of(1, 1, 1, 2, 1), target.reads());
    }

    @Test
    void onlyReadsFieldsUsedByTheActiveBranch() {
        val target = new Target();
        val view = new ClientEntityView(target);
        val named = HealthBarSelector.conditions(NbtCompound.fromMap(Map.of(
            "enemy", Map.of("entity-types", List.of("hostile")))));
        val raw = NbtCompound.fromMap(Map.of("entity-condition", Map.of("names", List.of("其他"))));
        assertTrue(HealthBarSelector.compile(raw.putString("rule", "enemy || this"), named).test(view));
        assertTrue(HealthBarSelector.compile(raw.putString("rule", "enemy"), named).test(view));
        assertEquals(List.of(0, 0, 1, 0, 0), target.reads());
        raw.remove("rule");
        assertFalse(HealthBarSelector.compile(raw, named).test(view));
        assertEquals(List.of(1, 0, 1, 0, 0), target.reads());
    }

    @Test
    void oldServersStillSelectByNameOrTypeAndDoNotExpandUnusedNames() {
        val target = new Target();
        val view = new ClientEntityView(target);
        val legacy = new NbtCompound().putCompound("names", new NbtCompound())
            .putCompound("entity-types", new NbtCompound().putBoolean("hostile", true));
        assertTrue(HealthBarSelector.compile(legacy, Map.of()).test(view));
        assertEquals(List.of(0, 0, 1, 0, 0), target.reads());
        legacy.putCompound("entity-types", new NbtCompound().putBoolean("minecraft:zombie", true));
        legacy.putCompound("names", new NbtCompound().putBoolean("其他", true));
        assertTrue(HealthBarSelector.compile(legacy, Map.of()).test(view));
        legacy.putCompound("entity-types", new NbtCompound().putBoolean("minecraft:cow", true));
        assertFalse(HealthBarSelector.compile(legacy, Map.of()).test(view));
        legacy.putCompound("names", new NbtCompound().putBoolean("首领", true));
        assertTrue(HealthBarSelector.compile(legacy, Map.of()).test(view));
        assertEquals(List.of(1, 1, 1, 0, 0), target.reads());
    }

    @Test
    void malformedOrMissingConditionsNeverBecomeUnconditionalMatches() {
        val named = HealthBarSelector.conditions(NbtCompound.fromMap(Map.of(
            "valid", Map.of("health", Map.of("max", 6.0)), "broken", Map.of("names", List.of()))));
        assertEquals(List.of("valid"), List.copyOf(named.keySet()));
        assertTrue(HealthBarSelector.compile(new NbtCompound().putString("rule", "valid"), named).test(new Target()));
        for (val rule : List.of("!broken", "valid || !missing", "!this", "valid &&")) {
            val raw = new NbtCompound().putString("rule", rule);
            assertThrows(IllegalArgumentException.class, () -> HealthBarSelector.compile(raw, named));
        }
        assertThrows(IllegalArgumentException.class, () -> HealthBarSelector.compile(new NbtCompound(), named));
        val mixed = new NbtCompound().putString("rule", "valid")
            .putCompound("names", new NbtCompound().putBoolean("首领", true));
        assertThrows(IllegalArgumentException.class, () -> HealthBarSelector.compile(mixed, named));
    }
}
