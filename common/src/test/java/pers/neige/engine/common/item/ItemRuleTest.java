package pers.neige.engine.common.item;

import static org.junit.jupiter.api.Assertions.*;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.junit.jupiter.api.Test;

class ItemRuleTest {
    @Test
    void onlyAParsedBareNameCanSkipTheFullEvaluation() {
        val rule = ItemRule.compile(null, "rare.gem");
        assertEquals("rare.gem", rule.directName());
        assertTrue(rule.test("rare.gem"::equals));
        assertFalse(rule.test("another"::equals));
        assertNull(ItemRule.legacy("rare.gem").directName());
        assertNull(ItemRule.compile(Map.of("name", "Gem"), null).directName());
        for (val expression : new String[]{"this", "!rare.gem", "this || rare.gem", "rare.gem && rare.gem"}) {
            assertNull(ItemRule.compile(Map.of("name", "Gem"), expression).directName(), expression);
        }
        val custom = new ItemRule(rule.names(), lookup -> !lookup.test("rare.gem"));
        assertNull(custom.directName());
        assertFalse(custom.test("rare.gem"::equals));
        assertNull(new ItemRule(Set.of("missing"), rule.root()).directName());
    }

    @Test
    void evaluatesRepeatedNamesAndLocalOnlyOncePerCall() {
        val rule = ItemRule.compile(Map.of("name", "Gem"), "this && this && !bad && !bad && (good || unused)");
        assertEquals(Set.of("bad", "good", "unused"), rule.names());
        val reads = new HashMap<String, Integer>();
        assertTrue(rule.test(id -> {
            reads.merge(id, 1, Integer::sum);
            return !id.equals("bad");
        }));
        assertEquals(Map.of("this", 1, "bad", 1, "good", 1), reads);
        reads.clear();
        assertFalse(rule.test(id -> {
            reads.merge(id, 1, Integer::sum);
            return false;
        }));
        assertEquals(Map.of("this", 1), reads);
        val legacy = ItemRule.legacy("this & this | other");
        assertEquals(Set.of("this", "other"), legacy.names());
        assertTrue(legacy.test(id -> {
            reads.merge(id, 1, Integer::sum);
            return true;
        }));
        assertEquals(Map.of("this", 2), reads);
    }
}
