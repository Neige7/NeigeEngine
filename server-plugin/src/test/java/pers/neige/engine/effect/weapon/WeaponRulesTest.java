package pers.neige.engine.effect.weapon;

import java.io.IOException;
import java.util.List;
import java.util.Map;
import java.util.Set;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class WeaponRulesTest {
    @Test
    void onlyRegisteredKeysAndKnownPhasesAreInputs() {
        val keys = Set.of("strike");
        for (val input : List.of("left", "right", "key:strike:press", "key:strike:release",
                "key:strike:short", "key:strike:long")) assertTrue(WeaponRules.validInput(input, keys));
        for (val input : List.of("key:missing:press", "key:strike", "key:strike:tick", "key:strike:long:",
                "cast", "")) assertFalse(WeaponRules.validInput(input, keys));
    }

    @Test
    void aBranchAcceptsAtMostOneStepPerInput() throws Exception {
        val inputs = Map.of("fast", "left", "heavy", "right", "other", "left");
        assertEquals(Map.of("left", "fast", "right", "heavy"),
            WeaponRules.branches("sword", List.of("fast", "heavy"), inputs));
        assertThrows(IOException.class, () -> WeaponRules.branches("sword", List.of("missing"), inputs));
        assertThrows(IOException.class, () -> WeaponRules.branches("sword", List.of("other", "fast"), inputs));
    }
}
