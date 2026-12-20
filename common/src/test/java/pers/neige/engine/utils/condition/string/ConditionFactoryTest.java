package pers.neige.engine.utils.condition.string;

import java.io.IOException;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;

import static org.junit.jupiter.api.Assertions.*;

class ConditionFactoryTest {
    @Test
    void keepsIndexHintsAndRejectsInvalidNegatedLeaves() {
        val condition = ConditionFactory.compile("包含: &bGem");
        val fragments = new HashSet<String>();
        condition.loadFragments(fragments);
        assertEquals(Set.of("§bGem"), fragments);
        assertEquals(fragments, condition.getRequiredFragments());
        assertTrue(condition.test("my §bGem", Map.of()));
        assertTrue(ConditionFactory.valid(Map.of("none", List.of("正则: Gem.*", "长度>=: 3"))));
        assertFalse(ConditionFactory.valid(Map.of("not", "正则: [")));
        assertFalse(ConditionFactory.valid(Map.of("any-not", List.of("unknown: Gem"))));
    }

    @Test
    void rejectsNullAndOverdeepOperandsBeforeEncoding() {
        assertThrows(IllegalArgumentException.class, () -> ConditionFactory.normalize(Collections.singletonList(null)));
        assertThrows(IllegalArgumentException.class, () -> ConditionFactory.normalize(Collections.singletonMap("not", null)));
        assertThrows(IllegalArgumentException.class, () -> ConditionFactory.normalize(Collections.singletonMap(null, "A")));
        Object raw = "A";
        for (int i = 0; i < 8; i++) raw = List.of("B", raw);
        val nested = Map.of("not", raw);
        val normalized = ConditionFactory.normalize(nested);
        assertEquals(normalized, ConditionFactory.normalize(normalized));
        assertDoesNotThrow(() -> NbtCodec.encode(new NbtCompound().put("condition", normalized)));
        assertThrows(IllegalArgumentException.class, () -> ConditionFactory.normalize(List.of(nested)));
        assertThrows(IllegalArgumentException.class, () -> ConditionFactory.normalize(List.of("A", nested.get("not"))));
    }

    @Test
    void preservesMixedOperandsAcrossNbt() throws IOException {
        val raw = Map.of("any", List.of("equals: A", Map.of("not", "contains: B"),
            List.of("starts: B", Map.of("ends", "C"))));
        val normalized = ConditionFactory.normalize(raw);
        val wire = NbtCodec.encode(new NbtCompound().put("condition", normalized));
        val received = NbtCodec.decode(wire).toJava().get("condition");
        assertTrue(ConditionFactory.valid(received));
        val before = ConditionFactory.compile(raw);
        val after = ConditionFactory.compile(received);
        for (val value : List.of("A", "B", "BC", "CB", "C")) {
            assertEquals(before.test(value), after.test(value), value);
        }
        assertEquals(List.of("A", "B"), ConditionFactory.normalize(List.of("A", "B")));
    }
}
