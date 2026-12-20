package pers.neige.engine.client.gui.tooltip;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.item.ItemRule;
import pers.neige.engine.common.nbt.ItemNbtPath;
import pers.neige.engine.utils.condition.string.ConditionFactory;

class ClientItemConditionTest {
    @Test
    void stringOperatorsMatchServerVocabulary() {
        assertTrue(ConditionFactory.compile("starts: prefix").test("prefix-value"));
        assertTrue(ConditionFactory.compile("ends: suffix").test("value-suffix"));
        assertTrue(ConditionFactory.compile("contains: &c").test("hello §cworld"));
        assertTrue(ConditionFactory.compile("length>=: 4").test("1234"));
        assertTrue(ConditionFactory.compile("length: 4").test("rare"));
        assertTrue(ConditionFactory.compile("length: 03").test("Gem"));
        assertTrue(ConditionFactory.compile("length=: +3").test("Gem"));
        assertFalse(ConditionFactory.compile("length: 02").test("Gem"));
        assertFalse(ConditionFactory.compile("length>: 2.5").test("Gem"));
        assertFalse(ConditionFactory.compile("长度: 1").test("rare"));
        assertTrue(ConditionFactory.compile("匹配: match-.*").test("match-value"));
        assertFalse(ConditionFactory.compile(">=: 20").test("12"));
        assertFalse(ConditionFactory.compile("regex: [").test("value"));
    }

    @Test
    void nbtPathsPreserveEscapedKeysAndClientAliases() {
        assertEquals(List.of("neige", "tier"), ItemNbtPath.keys("neige`tier"));
        assertEquals(List.of("a`b", "c.d"), ItemNbtPath.keys("a\\`b`c.d"));
        assertEquals(List.of("a", "b", "c"), ItemNbtPath.keys("a.b/c"));
    }

    @Test
    void nestedStringConditionMapsMatchServerComposition() {
        assertTrue(ConditionFactory.compile(Map.of(
            "all", List.of("contains: hello", Map.of("not", "contains: goodbye"))
        )).test("hello world"));
        assertTrue(ConditionFactory.compile(Map.of(
            "any", List.of("equals: no", "contains: world")
        )).test("hello world"));
        assertTrue(ConditionFactory.compile(Map.of(
            "none", List.of("contains: goodbye", "equals: no")
        )).test("hello world"));
        assertFalse(ConditionFactory.compile(Map.of(
            "any-not", List.of("contains: hello", "contains: world")
        )).test("hello world"));
        assertFalse(ConditionFactory.compile(Map.of()).test("hello world"));
    }

    @Test
    void namedAndInlineLeavesCompileOnceForEachLoadedDefinition() {
        val reads = new AtomicInteger();
        val regex = Map.of("regex", new Object() {
            @Override
            public String toString() {
                reads.incrementAndGet();
                return "Gem.*";
            }
        });
        Map<String, Object> named = Map.of("any", List.of(Map.of("name", regex), Map.of("lore", regex)));
        new ClientItemCondition.Catalog(Map.of("gem", named));
        assertEquals(2, reads.get());
        Map<String, Object> inline = Map.of("components", Map.of("minecraft:custom_name", regex),
            "index-lore", Map.of("+1", regex), "nbt", Map.of("gem", regex));
        new ClientItemCondition(inline, null, ItemRule.compile(inline, "this && gem"), true);
        assertEquals(5, reads.get());
        new ClientItemCondition.Catalog(Map.of("gem", named));
        assertEquals(7, reads.get());
    }

    @Test
    void ruleParserSupportsPrecedenceParenthesesAndNegation() {
        assertTrue(ItemRule.legacy("air & !stone").test(name -> name.equals("air")));
        assertTrue(ItemRule.compile(null, "(air || stone) && !stone").test(name -> name.equals("air")));
        try {
            ItemRule.compile(null, "air && (stone");
        } catch (IllegalArgumentException expected) {
            return;
        }
        throw new AssertionError("Malformed expression should be rejected");
    }

    @Test
    void compositeConditionsIncludeNoneAnyNotAndEmptyLoreRules() {
        assertTrue(ItemRule.compile(null, "!stone && (air || none)").test(name -> name.equals("air")));
        assertFalse(ItemRule.compile(null, "air && stone").test(name -> name.equals("air")));
    }
}
