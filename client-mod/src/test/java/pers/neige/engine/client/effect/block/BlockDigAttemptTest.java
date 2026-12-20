package pers.neige.engine.client.effect.block;

import com.google.gson.JsonObject;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;

import static org.junit.jupiter.api.Assertions.*;

class BlockDigAttemptTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private static final @NonNull UUID ID = new UUID(1, 2);
    private final @NonNull BlockDigAttempt press = new BlockDigAttempt(packet(Phase.HOLD, 0, 0));

    private static @NonNull BlockDig packet(@NonNull Phase phase, int step, double progress) {
        return new BlockDig(WORLD, -1, 100, 3, ID, 7, step, phase, progress);
    }

    @Test
    void eachSampleNeedsARealHoldAndOnlyReadyCanRequestCompletion() {
        assertNull(press.held());
        assertFalse(press.accept(packet(Phase.READY, 1, 1)));
        assertTrue(press.accept(packet(Phase.START, 0, 0)));
        assertFalse(press.accept(packet(Phase.START, 0, 0)));
        assertNull(press.held());
        assertTrue(press.accept(packet(Phase.PROGRESS, 1, .15)));
        assertEquals(1, press.stage(true));
        assertEquals(packet(Phase.HOLD, 1, 0), press.held());
        assertNull(press.held());
        assertTrue(press.accept(packet(Phase.PROGRESS, 5, .7)));
        assertEquals(7, press.stage(true));
        assertFalse(press.accept(packet(Phase.PROGRESS, 6, .5)));
        assertFalse(press.accept(packet(Phase.READY, 5, 1)));
        assertTrue(press.accept(packet(Phase.READY, 7, 1)));
        assertEquals(9, press.stage(true));
        assertFalse(press.accept(packet(Phase.PROGRESS, 8, .95)));
        assertFalse(press.finishing());
        assertEquals(packet(Phase.FINISH, 7, 0), press.held());
        assertTrue(press.finishing());
        assertNull(press.held());
        assertFalse(press.accept(packet(Phase.READY, 8, 1)));
        // A block update can withdraw the visible crack before the receipt arrives.
        assertEquals(-1, press.stage(false));
        assertTrue(press.accept(packet(Phase.END, 7, 0)));
        assertFalse(press.active());
        assertNull(press.abort());
        val state = new JsonObject();
        press.describe(state);
        assertEquals("end", state.get("phase").getAsString());
        assertEquals(7, state.get("step").getAsInt());
        assertEquals(1d, state.get("progress").getAsDouble());
        assertEquals(-1, state.get("stage").getAsInt());
        assertEquals(9, state.get("max-stage").getAsInt());
    }

    @Test
    void previousPressSamePositionNewInstanceOrLateStepCannotClearCurrentCracks() {
        assertTrue(press.accept(packet(Phase.START, 0, 0)));
        assertTrue(press.accept(packet(Phase.PROGRESS, 3, .5)));
        assertFalse(press.accept(new BlockDig(WORLD, -1, 100, 3, ID, 6, 9, Phase.END, 0)));
        assertFalse(press.accept(new BlockDig(WORLD, -1, 100, 3, new UUID(2, 1), 7, 9, Phase.END, 0)));
        assertFalse(press.accept(new BlockDig(WORLD, -2, 100, 3, ID, 7, 9, Phase.END, 0)));
        assertFalse(press.accept(new BlockDig("minecraft:the_end", -1, 100, 3, ID, 7, 9, Phase.END, 0)));
        assertFalse(press.accept(packet(Phase.END, 2, 0)));
        assertTrue(press.active());
        assertEquals(5, press.stage(true));
        assertEquals(packet(Phase.HOLD, 3, 0), press.held());
    }

    @Test
    void releaseBetweenReadyAndTheNextHeldInputCannotFinishOrRestart() {
        assertTrue(press.accept(packet(Phase.START, 0, 0)));
        assertTrue(press.accept(packet(Phase.READY, 1, 1)));
        assertEquals(packet(Phase.ABORT, 1, 0), press.abort());
        assertFalse(press.active());
        assertNull(press.held());
        assertNull(press.abort());
        assertFalse(press.accept(packet(Phase.START, 0, 0)));
        assertFalse(press.accept(packet(Phase.END, 1, 0)));
    }

    @Test
    void deniedStartCanEndAtStepZeroAndOnlyValidSamplesResetTheTimeout() {
        for (int i = 0; i < 40; i++) assertFalse(press.expired());
        assertTrue(press.accept(packet(Phase.END, 0, 0)));
        assertFalse(press.active());
        assertNull(press.held());
        val pending = new BlockDigAttempt(press.initial);
        assertTrue(pending.accept(packet(Phase.START, 0, 0)));
        for (int i = 0; i < 40; i++) assertFalse(pending.expired());
        assertTrue(pending.accept(packet(Phase.PROGRESS, 1, .4)));
        for (int i = 0; i < 40; i++) assertFalse(pending.expired());
        assertFalse(pending.accept(packet(Phase.PROGRESS, 1, .4)));
        assertTrue(pending.expired());
    }
}
