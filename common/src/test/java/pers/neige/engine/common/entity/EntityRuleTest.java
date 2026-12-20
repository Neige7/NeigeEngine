package pers.neige.engine.common.entity;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class EntityRuleTest {
    private record Mob(@NonNull String name, @NonNull String entityType, boolean hostile,
                       double health, double maxHealth) implements EntityView {
        @Override public @NonNull String name(boolean ignoreColor) { return ignoreColor ? name : "§c" + name; }
        @Override public @NonNull String category() { return hostile ? "monster" : "creature"; }
    }

    private static final @NonNull Mob BOSS = new Mob("炎魔", "minecraft:blaze", true, 12.5, 150);
    private static final @NonNull Mob COW = new Mob("奶牛", "minecraft:cow", false, 10, 10);
    private static final @NonNull EntityCondition NAME = EntityCondition.compile(Map.of("names", List.of("炎魔")));
    private static final @NonNull EntityCondition HOSTILE = EntityCondition.compile(Map.of("entity-types", List.of("hostile")));
    private static final @NonNull EntityCondition LOW = EntityCondition.compile(Map.of("health", Map.of("max", 10)));

    @Test
    void directNamedRuleUsesItsOwnDefinitionsAndTheCurrentView() {
        val first = EntityRule.compile(LOW, "mob", Map.of("mob", HOSTILE));
        val next = EntityRule.compile(HOSTILE, "mob", Map.of("mob", LOW));
        assertTrue(first.matches(BOSS));
        assertFalse(first.matches(COW));
        assertFalse(next.matches(BOSS));
        assertTrue(next.matches(COW));
        assertThrows(IllegalArgumentException.class, () -> EntityRule.compile(LOW, "mob", Map.of()));
    }

    @Test
    void combinesDifferentFieldsAndIncludesBothBounds() {
        val condition = EntityCondition.compile(Map.of("names", List.of("炎魔", "奶牛"),
            "entity-types", List.of("hostile", "minecraft:cow"),
            "health", Map.of("min", 10, "max", 12.5), "max-health", Map.of("min", 10, "max", 150)));
        assertTrue(condition.matches(BOSS));
        assertTrue(condition.matches(COW));
        assertFalse(condition.matches(new Mob("炎魔王", "minecraft:blaze", true, 12.5, 150)));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:pig", false, 12.5, 150)));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:blaze", true, 12.51, 150)));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:blaze", true, 12.5, 151)));
        assertTrue(EntityCondition.compile(Map.of("health", Map.of("min", 10, "max", 10))).matches(COW));
        assertFalse(EntityCondition.compile(Map.of("max-health", Map.of("min", 151))).matches(BOSS));
        assertFalse(LOW.matches(new Mob("炎魔", "minecraft:blaze", true, Double.NaN, 150)));
        assertFalse(LOW.matches(new Mob("炎魔", "minecraft:blaze", true, -1, 150)));
    }

    @Test
    void usesItemTextOperatorsForColorTypeAndCategory() {
        val boss = EntityCondition.compile(Map.of(
            "name", Map.of("all", List.of("starts: &c", "contains: 炎", "ends: 魔", "length=: 4")),
            "entity-type", "minecraft:blaze", "category", "monster", "health", Map.of("min", 12.5)));
        assertTrue(boss.matches(BOSS));
        assertFalse(boss.matches(COW));
        assertTrue(EntityCondition.compile(Map.of("name", "equals: &c炎魔")).matches(BOSS));
        assertFalse(EntityCondition.compile(Map.of("name", "炎魔")).matches(BOSS));
        assertTrue(EntityCondition.compile(Map.of("name", "炎魔", "ignore-color", true)).matches(BOSS));
        assertFalse(EntityCondition.compile(Map.of("name", "equals-raw: &c炎魔")).matches(BOSS));
        assertTrue(EntityCondition.compile(Map.of("name", "equals-raw: §c炎魔")).matches(BOSS));
        assertTrue(EntityCondition.compile(Map.of("entity-type", Map.of("equals", "minecraft:blaze"))).matches(BOSS));
        assertTrue(EntityCondition.compile(Map.of("entity-type", "contains:blaze")).matches(BOSS));
        assertTrue(EntityCondition.compile(Map.of("category", "regex: ^crea.*e$")).matches(COW));
        assertFalse(EntityCondition.compile(Map.of("category", "creature")).matches(BOSS));
        assertFalse(EntityCondition.compile(Map.of("entity-type", "example:blaze")).matches(BOSS));
        assertTrue(NAME.matches(BOSS));
    }

    @Test
    void comparesHealthAsDoublesWithStrictAndInclusiveBoundsAndNestedGroups() {
        val condition = EntityCondition.compile(Map.of(
            "health", Map.of("all", List.of(">=: 12.5", "<: 13", Map.of("not", "<: 12.5"))),
            "max-health", Map.of("any", List.of("equals: 120", Map.of("equals", 150)))));
        assertTrue(condition.matches(BOSS));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:blaze", true, Math.nextDown(12.5), 150)));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:blaze", true, 13, 150)));
        assertFalse(condition.matches(new Mob("炎魔", "minecraft:blaze", true, 12.5, Math.nextUp(150.0))));
        val parts = List.of(">: 10", "<=: 12.5");
        for (val op : List.of("not", "any-not")) {
            val negated = EntityCondition.compile(Map.of("health", Map.of(op, parts)));
            assertFalse(negated.matches(BOSS));
            assertTrue(negated.matches(COW));
            assertFalse(negated.matches(new Mob("", "", false, Double.NaN, 0)));
            assertFalse(negated.matches(new Mob("", "", false, Double.POSITIVE_INFINITY, 0)));
            assertFalse(negated.matches(new Mob("", "", false, -1, 0)));
        }
        assertFalse(EntityCondition.compile(Map.of("health", Map.of("none", parts))).matches(COW));
        assertTrue(EntityCondition.compile(Map.of("health", Map.of("none", List.of(">: 12.5", "<: 10")))).matches(COW));
        assertTrue(EntityCondition.compile(Map.of("health", parts)).matches(BOSS));
        assertFalse(EntityCondition.compile(Map.of("health", parts)).matches(COW));
        assertTrue(EntityCondition.compile(Map.of("health", "等于: 12.5")).matches(BOSS));
    }

    @Test
    void roundTripsMixedExpressionListsAndPreservesOldCapabilities() throws IOException {
        val types = new ArrayList<Object>(List.of("minecraft:blaze", Map.of("not", "minecraft:cow")));
        val advanced = EntityCondition.compile(Map.of("entity-type", Map.of("any", types),
            "name", Map.of("all", List.of("炎魔", Map.of("not", "contains: &c"))), "ignore-color", true));
        types.clear();
        val named = Map.of("low", LOW, "red", advanced);
        val inline = EntityCondition.compile(Map.of("health", Map.of("all", List.of(">=: 10", Map.of("not", ">: 12.5")))));
        val rule = EntityRule.compile(inline, "this && red", named);
        val packet = rule.writeTo(new NbtCompound().putCompound("conditions", EntityCondition.toNbt(named)));
        val payload = NbtCodec.decode(NbtCodec.encode(packet));
        val restored = EntityRule.fromNbt(payload, EntityCondition.readAll(payload.getCompound("conditions")));
        assertEquals(packet, payload);
        assertTrue(restored.matches(BOSS));
        assertFalse(restored.matches(COW));
        assertTrue(restored.requiresAdvanced());
        for (val candidate : List.of(EntityRule.compile(NAME, "this || red", named),
            EntityRule.compile(inline, "low", named), EntityRule.compile(advanced, null, named),
            EntityRule.compile(EntityCondition.compile(Map.of("category", "monster")), null, named),
            EntityRule.compile(EntityCondition.compile(Map.of("max-health", "equals: 150")), null, named))) {
            assertTrue(candidate.requiresAdvanced());
            assertNull(candidate.legacy());
        }
        assertFalse(EntityRule.compile(HOSTILE, "this || low", named).requiresAdvanced());
        assertFalse(EntityRule.compile(NAME, null, named).requiresAdvanced());
        val copy = advanced.toNbt();
        copy.getCompound("entity-type").remove("any");
        assertEquals(packet.getCompound("conditions").getCompound("red"), advanced.toNbt());
    }

    @Test
    void rejectsConflictsAndInvalidExpressionsIncludingNegation() {
        for (val invalid : List.of(Map.of("name", "a", "names", List.of("b")),
            Map.of("entity-type", "minecraft:husk", "entity-types", List.of("hostile")),
            Map.of("ignore-color", true), Map.of("name", "a", "ignore-color", "true"),
            Map.of("names", List.of("a"), "ignore-color", false), Map.of("category", List.of()),
            Map.of("entity-type", Map.of("not", "regex: [")), Map.of("name", Map.of("none", List.of(" "))),
            Map.of("name", Map.of("not", "unknown: condition")), Map.of("entity-type", "minecraft:BLAZE"),
            Map.of("health", Map.of("min", 10, ">", 9)), Map.of("health", Map.of("not", "contains: 1")),
            Map.of("health", Map.of("none", List.of())), Map.of("max-health", Map.of("any", List.of(">=: 1", true))),
            Map.of("health", Map.of("not", Map.of("min", 4))), Map.of("health", ">=: -0.1"),
            Map.of("health", "equals: NaN"), Map.of("health", Map.of("<", Double.POSITIVE_INFINITY)),
            Map.of("max-health", ">=:"), Map.of("health", "  "))) {
            assertThrows(IllegalArgumentException.class, () -> EntityCondition.compile(invalid), invalid.toString());
        }
    }

    @Test
    void readsOnlyReachedBranchesAndLeavesTheNameUntilLast() {
        val view = new EntityView() {
            public @NonNull String name() { throw new AssertionError(); }
            public @NonNull String entityType() { throw new AssertionError(); }
            public boolean hostile() { return true; }
            public double health() { return 50; }
            public double maxHealth() { throw new AssertionError(); }
        };
        assertTrue(EntityRule.compile(NAME, "enemy || this", Map.of("enemy", HOSTILE)).matches(view));
        assertFalse(EntityRule.compile(NAME, "low && this", Map.of("low", LOW)).matches(view));
        assertFalse(EntityCondition.compile(Map.of("names", List.of("炎魔"), "health", Map.of("max", 10))).matches(view));
        assertFalse(HOSTILE.matches(new EntityView() {
            public @NonNull String name() { throw new AssertionError(); }
            public @NonNull String entityType() { throw new AssertionError(); }
            public boolean hostile() { return false; }
            public double health() { throw new AssertionError(); }
            public double maxHealth() { throw new AssertionError(); }
        }));
    }

    @Test
    void snapshotsDefinitionsAndScopesThisToTheCurrentRule() {
        val names = new ArrayList<>(List.of("炎魔"));
        val local = EntityCondition.compile(Map.of("names", names));
        val named = new HashMap<>(Map.of("low", LOW, "hostile", HOSTILE));
        val compiled = EntityRule.compile(local, "low || (this && hostile)", named);
        val other = EntityRule.compile(LOW, "this && !hostile", named);
        val unused = EntityRule.compile(local, "low", named);
        named.clear();
        names.clear();
        assertEquals(Set.of("low", "hostile"), compiled.names());
        assertTrue(compiled.matches(BOSS));
        assertTrue(compiled.matches(COW));
        assertFalse(other.matches(BOSS));
        assertTrue(other.matches(COW));
        assertFalse(unused.matches(BOSS));
        assertTrue(unused.matches(COW));
        assertTrue(EntityRule.compile(local, null, Map.of()).matches(BOSS));
    }

    @Test
    void roundTripsTypedListsRangesAndRuleThroughTheActualCodec() throws IOException {
        val ids = Map.of("elite.mobs", HOSTILE, "low", LOW);
        val named = EntityCondition.readAll(NbtCodec.decode(NbtCodec.encode(EntityCondition.toNbt(ids))));
        val inline = EntityCondition.compile(Map.of("names", List.of("炎魔"), "max-health", Map.of("min", 150)));
        val original = EntityRule.compile(inline, "this && (elite.mobs || !low)", ids);
        val settings = original.writeTo(new NbtCompound().putString("type", "hud"));
        val payload = NbtCodec.decode(NbtCodec.encode(settings));
        val restored = EntityRule.fromNbt(payload, named);
        assertTrue(restored.matches(BOSS));
        assertFalse(restored.matches(COW));
        assertEquals(settings, restored.writeTo(new NbtCompound().putString("type", "hud")));
        assertEquals(List.of("炎魔"), payload.getCompound("entity-condition").getList("names").toJava());
        assertThrows(IllegalArgumentException.class, () -> EntityRule.fromNbt(payload, Map.of("elite.mobs", HOSTILE)));
        EntityRule.compile(null, "low", named).writeTo(payload);
        assertFalse(payload.contains("entity-condition"));
        EntityRule.compile(NAME, null, named).writeTo(payload);
        assertFalse(payload.contains("rule"));
        assertTrue(EntityRule.fromNbt(payload, Map.of()).matches(BOSS));
    }

    @Test
    void oldClientsOnlyReceiveRepresentableDisjunctions() {
        val named = Map.of("enemy", HOSTILE, "low", LOW);
        val old = EntityRule.compile(NAME, "(this || enemy)", named).legacy();
        assertEquals(Map.of("names", Map.of("炎魔", true), "entity-types", Map.of("hostile", true)), old.toJava());
        assertTrue(EntityRule.compile(NAME, "enemy", named).legacy().getCompound("names").values().isEmpty());
        assertTrue(EntityRule.compile(NAME, null, named).legacy().getCompound("entity-types").values().isEmpty());
        for (val expression : List.of("!enemy", "this && enemy", "enemy || low")) {
            assertNull(EntityRule.compile(NAME, expression, named).legacy());
        }
        val both = EntityCondition.compile(Map.of("names", List.of("炎魔"), "entity-types", List.of("hostile")));
        assertNull(EntityRule.compile(both, null, named).legacy());
    }

    @Test
    void rejectsMalformedAndUnknownFieldsBeforeMatching() {
        for (val invalid : List.of(Map.of(), Map.of("names", "炎魔"), Map.of("names", List.of()),
            Map.of("names", List.of(" ", "ok")), Map.of("names", List.of(123)),
            Map.of("entity-types", List.of("blaze")), Map.of("entity-types", List.of("minecraft:BLAZE")),
            Map.of("names", List.of("ok"), "entitiy-types", List.of("hostile")),
            Map.of("health", 10), Map.of("health", Map.of()), Map.of("health", Map.of("min", "0")),
            Map.of("health", Map.of("min", -1)), Map.of("health", Map.of("min", 1, "max", 0)),
            Map.of("max-health", Map.of("min", 0, "mx", 10)), Map.of("max-health", Map.of("min", Double.NaN)),
            Map.of("health", Map.of("max", Double.POSITIVE_INFINITY)))) {
            assertThrows(IllegalArgumentException.class, () -> EntityCondition.compile(invalid), invalid.toString());
        }
        for (val id : List.of("", "this", " bad", "bad ", "a||b", "a&b", "a!b", "a(b)", "a\nb")) {
            assertThrows(IllegalArgumentException.class, () -> EntityCondition.toNbt(Map.of(id, NAME)), id);
        }
        assertThrows(IllegalArgumentException.class, () -> EntityCondition.readAll(new NbtCompound().putBoolean("bad", true)));
    }

    @Test
    void rejectsUnknownReferencesAndWrongWireTypesEvenInUnreachableBranches() {
        val named = Map.of("a", NAME);
        for (val expression : List.of("", " ", "!missing", "a || missing", "a & a", "a | a", "a ||", "(a", "a && )")) {
            assertThrows(IllegalArgumentException.class, () -> EntityRule.compile(NAME, expression, named), expression);
        }
        assertThrows(IllegalArgumentException.class, () -> EntityRule.compile(null, null, named));
        assertThrows(IllegalArgumentException.class, () -> EntityRule.compile(null, "a || !this", named));
        assertThrows(IllegalArgumentException.class, () -> EntityRule.fromNbt(
            new NbtCompound().putString("entity-condition", "a").putString("rule", "a"), named));
        assertThrows(IllegalArgumentException.class, () -> EntityRule.fromNbt(
            new NbtCompound().putCompound("entity-condition", NAME.toNbt()).putBoolean("rule", true), named));
    }

    @Test
    void keepsItemConditionAndLegacyExpressionSemantics() {
        assertTrue(ItemRule.compile(Map.of("name", "Gem"), "this || x").test("this"::equals));
        assertThrows(IllegalArgumentException.class, () -> ItemRule.compile(null, "a || this"));
        assertThrows(IllegalArgumentException.class, () -> ItemRule.compile(null, "a | b"));
        assertEquals(Set.of("this", "a", "b"), ItemRule.legacy("this & a | b").names());
    }
}
