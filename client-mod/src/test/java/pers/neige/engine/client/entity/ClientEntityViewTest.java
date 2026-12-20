package pers.neige.engine.client.entity;

import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.entity.EntityCondition;
import pers.neige.engine.common.entity.EntityRule;
import pers.neige.engine.common.entity.EntityView;

import static org.junit.jupiter.api.Assertions.*;

class ClientEntityViewTest {
    private static final class Mob implements EntityView {
        int colored, plain, legacy, category, type;
        @Override public @NonNull String name() { legacy++; return "试炼首领"; }
        @Override public @NonNull String name(boolean ignoreColor) {
            if (ignoreColor) { plain++; return "试炼首领"; }
            colored++;
            return "§c试炼首领";
        }
        @Override public @NonNull String entityType() { type++; return "minecraft:husk"; }
        @Override public @NonNull String category() { category++; return "monster"; }
        @Override public boolean hostile() { throw new AssertionError(); }
        @Override public double health() { throw new AssertionError(); }
        @Override public double maxHealth() { throw new AssertionError(); }

        @NonNull List<Integer> reads() { return List.of(colored, plain, legacy, category, type); }
    }

    @Test
    void sharesEachNameVariantAndClassificationOnlyForOneSelectionPass() {
        val mob = new Mob();
        val view = new ClientEntityView(mob);
        val named = Map.of(
            "plain", EntityCondition.compile(Map.of("name", "试炼首领", "ignore-color", true)),
            "colored", EntityCondition.compile(Map.of("category", "monster", "entity-type", "minecraft:husk",
                "name", "equals: &c试炼首领")),
            "legacy", EntityCondition.compile(Map.of("names", List.of("试炼首领"))));
        assertFalse(EntityCondition.compile(Map.of("category", "creature", "name", "试炼首领")).matches(view));
        assertEquals(List.of(0, 0, 0, 1, 0), mob.reads());
        val rule = EntityRule.compile(null, "colored && plain && legacy", named);
        assertTrue(rule.matches(view));
        assertTrue(rule.matches(view));
        assertEquals(List.of(1, 1, 1, 1, 1), mob.reads());
        assertTrue(named.get("colored").matches(new ClientEntityView(mob)));
        assertEquals(List.of(2, 1, 1, 2, 2), mob.reads());
    }
}
