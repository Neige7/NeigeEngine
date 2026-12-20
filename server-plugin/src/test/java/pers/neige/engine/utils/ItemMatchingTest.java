package pers.neige.engine.utils;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

import java.util.BitSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.neigeitems.config.ConfigReader;
import pers.neige.engine.utils.condition.item.ConditionContainer;
import pers.neige.engine.utils.condition.item.ConditionInstance;
import pers.neige.engine.utils.condition.item.ExpressionContainer;
import pers.neige.engine.utils.condition.string.ConditionFactory;
import pers.neige.engine.utils.condition.string.StringCondition;
import pers.neige.engine.utils.index.item.legacy.LegacyItemIndex;
import pers.neige.engine.utils.index.item.legacy.owner.ItemOwner;

class ItemMatchingTest {
    @Test
    void emptyConditionMatchesNullWithoutBukkitRegistry() {
        assertTrue(new ConditionInstance(ConfigReader.parse(Map.of())).test(null));
    }

    @Test
    void batchExpressionsUseBothSingleAndDoubleBooleanOperators() {
        ConditionInstance diamond = new ConditionInstance(ConfigReader.parse(Map.of(
            "material", "equals: DIAMOND")));
        ConditionInstance iron = new ConditionInstance(ConfigReader.parse(Map.of(
            "material", "equals: IRON_INGOT")));
        ConditionContainer<ConditionContainer.InstanceWrapper> container = ConditionContainer.of(
            java.util.List.of(diamond, iron));
        var parser = new pers.neige.engine.utils.condition.item.ExpressionParser<ConditionContainer.InstanceWrapper>(
            id -> "diamond".equals(id) ? container.getOwners().get(0)
                : "iron".equals(id) ? container.getOwners().get(1) : null,
            container, "diamond && !iron | iron");

        BitSet diamondAndIron = new BitSet();
        diamondAndIron.set(0);
        BitSet onlyIron = new BitSet();
        onlyIron.set(1);
        assertTrue(parser.test(diamondAndIron));
        assertTrue(parser.test(onlyIron));
    }

    @Test
    void expressionParserRejectsMalformedInputAndSupportsUnknownNegation() {
        ConditionInstance empty = new ConditionInstance(ConfigReader.parse(Map.of()));
        ConditionContainer<ConditionContainer.InstanceWrapper> container = ConditionContainer.of(
            List.of(empty));
        ConditionContainer.InstanceWrapper owner = container.getOwners().get(0);
        var parser = new pers.neige.engine.utils.condition.item.ExpressionParser<
            ConditionContainer.InstanceWrapper>(
            id -> "known".equals(id) ? owner : null,
            container,
            "known && (!missing || known)");

        BitSet known = new BitSet();
        known.set(0);
        assertTrue(parser.test(known));
        assertTrue(new pers.neige.engine.utils.condition.item.ExpressionParser<
            ConditionContainer.InstanceWrapper>(
            id -> null, container, "!missing").test(new BitSet()));
        assertThrows(IllegalArgumentException.class, () ->
            new pers.neige.engine.utils.condition.item.ExpressionParser<
                ConditionContainer.InstanceWrapper>(
                id -> owner, container, "known && (known"));
    }

    @Test
    void expressionContainerCompilesSharedClausesOnce() {
        ConditionInstance empty = new ConditionInstance(ConfigReader.parse(Map.of()));
        ConditionContainer<ConditionContainer.InstanceWrapper> container = ConditionContainer.of(
            List.of(empty));
        var expressions = ExpressionContainer.of(
            List.of("known", "!missing", "known && !missing"),
            id -> "known".equals(id) ? container.getOwners().get(0) : null,
            container);

        BitSet matched = new BitSet();
        matched.set(0);
        assertTrue(expressions.testBitSet(matched).get(0));
        assertTrue(expressions.testBitSet(matched).get(1));
        assertTrue(expressions.testBitSet(matched).get(2));
    }

    @Test
    void stringConditionsRetainNumericLengthAndTextOperators() {
        StringCondition numeric = ConditionFactory.compile(">=: 2");
        StringCondition length = ConditionFactory.compile("length>=: 4");
        StringCondition raw = ConditionFactory.compile("contains-raw: §c");
        StringCondition nested = ConditionFactory.compile(Map.of(
            "all", List.of("contains: hello", Map.of("not", "contains: goodbye"))
        ));

        assertTrue(numeric.test("2.5"));
        assertTrue(length.test("test"));
        assertTrue(raw.test("§ctext"));
        assertTrue(nested.test("hello world"));
        assertFalse(length.test("no"));
    }

    @Test
    void legacyIndexKeepsBoundedSearchTextContract() {
        LegacyItemIndex<Object, ItemOwner> index = new LegacyItemIndex<>(Map.of());
        assertTrue(index.searchByName("ab").isEmpty());
        assertThrows(IllegalArgumentException.class, () -> index.searchByName("a"));
        assertThrows(IllegalArgumentException.class, () -> index.searchByLore("123456789"));
        assertThrows(IllegalArgumentException.class, () -> index.searchText(""));
    }

    @Test
    void trueIndexConditionDoesNotTurnAnUnconstrainedItemIntoLoreRequired() {
        Map<String, Object> index = new HashMap<>();
        index.put("0", null);
        Map<String, Object> config = new HashMap<>();
        config.put("index-lore", index);
        ConditionInstance condition = new ConditionInstance(ConfigReader.parse(config));

        assertTrue(condition.isEmpty());
        assertTrue(condition.test(null));
        assertFalse(ConditionFactory.compile(List.of()).test("anything"));
    }

}
