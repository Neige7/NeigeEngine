package pers.neige.engine.common.variable;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.IntStream;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;

class VariableTreeTest {
    private static @NonNull VariableTree<String> argument(@NonNull Map<?, ?> config) {
        return VariableTree.compile("test", Map.of("argument", config), Object::toString);
    }

    @Test
    void compilesOnceAndReturnsTypedLocalArguments() {
        val count = new AtomicInteger();
        val tree = VariableTree.compile("demo", Map.of(
            "value", "root", "default-value", "unknown",
            "literals", List.of(Map.of("key", "op", "names", List.of("double", "d"),
                "argument", Map.of("key", "amount", "type", "integer", "min", 1, "max", 99,
                    "default", 1, "value", "result", "fail-value", "invalid")))
        ), raw -> {
            count.incrementAndGet();
            return raw.toString();
        });
        assertEquals("root", tree.parse("").value());
        assertEquals("unknown", tree.parse("not_found").value());
        assertEquals("result", tree.parse("double").value());
        assertEquals(1, tree.parse("double").args().get("amount"));
        assertEquals("invalid", tree.parse("d_100").value());
        assertEquals(false, tree.parse("d_bad").args().get("amount_success"));
        assertEquals(Map.of("op", "d", "amount", 3, "op_success", true, "amount_success", true,
            "identifier", "demo", "params", "d_3_tail", "nextParam", "tail"), tree.parse("d_3_tail").args());
        IntStream.range(1, 100).parallel().forEach(i -> assertEquals(i, tree.parse("double_" + i).args().get("amount")));
        assertEquals(4, count.get());
    }

    @Test
    void appliesEscapesAndReadAll() {
        val text = argument(Map.of("type", "string", "key", "x", "value", "x", "max-length", 10));
        assertEquals("a_b", text.parse("a\\_b_tail").args().get("x"));
        assertEquals("a\\b", text.parse("a\\b").args().get("x"));
        assertEquals("a\\", text.parse("a\\\\_b").args().get("x"));
        assertNull(text.parse("12345678901"));
        val all = argument(Map.of("type", "string", "key", "x", "read-all", true, "value", "x"));
        assertEquals("a\\_b_tail", all.parse("a\\_b_tail").args().get("x"));
    }

    @Test
    void rejectsInvalidBoundsButAllowsEqualEndpoints() {
        for (val type : List.of("integer", "long", "float", "double")) {
            assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
                "key", "x", "type", type, "min", 2, "max", 1, "value", "ok")), type);
        }
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
            "key", "x", "type", "long", "min", Long.MAX_VALUE, "max", Long.MAX_VALUE - 1, "value", "ok")));
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
            "key", "x", "type", "string", "min-length", 2, "max-length", 1, "value", "ok")));
        for (val type : List.of("float", "double")) {
            assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
                "key", "x", "type", type, "min", "NaN", "value", "ok")));
            assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
                "key", "x", "type", type, "max", "1e400", "value", "ok")));
        }
        assertEquals("ok", argument(Map.of(
            "key", "x", "type", "integer", "min", 1, "max", 1, "value", "ok")).parse("1").value());
    }

    @Test
    void rejectsEmptyBranchesButAllowsRootFallback() {
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of("key", "x", "type", "integer")));
        assertThrows(IllegalArgumentException.class, () -> VariableTree.compile("test", Map.of(), Object::toString));
        assertEquals("fallback", VariableTree.compile("test",
            Map.of("default-value", "fallback"), Object::toString).parse("").value());
    }

    @Test
    void handlesTypesAndRejectsBadConfiguration() {
        Map<String, Object> examples = Map.of("boolean", true, "long", 9007199254740993L, "float", 4.5f, "double", -2.75);
        examples.forEach((type, example) -> {
            val tree = argument(Map.of("key", "x", "type", type, "value", "x"));
            assertEquals(example, tree.parse(example.toString()).args().get("x"));
        });
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of("key", "x", "type", "unknown", "value", "ok")));
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of("key", "player", "type", "long", "value", "ok")));
        assertThrows(IllegalArgumentException.class, () -> argument(Map.of(
            "key", "x", "type", "integer", "min", 1, "default", -1, "value", "ok")));
        assertThrows(IllegalArgumentException.class, () -> VariableTree.compile("demo",
            Map.of("literals", List.of(Map.of("key", "x", "value", "a"), Map.of("key", "X", "value", "b"))), Object::toString));
    }
}
