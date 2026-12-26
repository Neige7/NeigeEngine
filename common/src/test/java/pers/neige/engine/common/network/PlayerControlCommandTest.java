package pers.neige.engine.common.network;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PlayerControlCommandTest {
    @Test void flagsAreExplicitAndIndependent() {
        for (String flying : new String[]{"0","1"}) for (String allowed : new String[]{"0","1"}) {
            assertTrue(PlayerControlCommand.valid(new String[]{"flight", flying, allowed}));
        }
        for (String wrong : new String[]{"flight", "flight 1", "flight true 0", "flight 1 -1", "flight 0 1 1"}) {
            assertFalse(PlayerControlCommand.valid(wrong.split(" ")), wrong);
        }
    }

    @Test void namesAreSingleBoundedWordsAndStopHasNoName() {
        assertTrue(PlayerControlCommand.valid(new String[]{"emote"}));
        assertTrue(PlayerControlCommand.valid(new String[]{"emote", "挥手"}));
        assertTrue(PlayerControlCommand.valid(new String[]{"emote", "a".repeat(128)}));
        assertFalse(PlayerControlCommand.valid(new String[]{"emote", "a".repeat(129)}));
        assertFalse(PlayerControlCommand.valid(new String[]{"emote", "foo", "bar"}));
        assertFalse(PlayerControlCommand.valid(new String[]{"emote", ""}));
        assertFalse(PlayerControlCommand.valid(new String[]{"emote", "a\tb"}));
        assertFalse(PlayerControlCommand.valid(new String[]{"animate", "wave"}));
        assertFalse(PlayerControlCommand.valid(new String[0]));
    }
}
