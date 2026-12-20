package pers.neige.engine.effect.block;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockDig.Phase;
import static org.junit.jupiter.api.Assertions.*;

class BlockDigProgressTest {
    private final @NonNull UUID world = UUID.randomUUID();
    private final @NonNull UUID instance = UUID.randomUUID();
    private final @NonNull BlockDig request = new BlockDig("minecraft:overworld", -1, 70, 2, instance, 4, 0, Phase.HOLD, 0);
    private final @NonNull BlockDigProgress dig = new BlockDigProgress("rev", world, request, 10);

    @Test
    void vanillaMayArriveFirstButUnmatchedTimeCannotAdvanceProgress() {
        val pending = new BlockDigProgress.Window("rev", world, -1, 70, 2, 8, false);
        assertFalse(pending.expired(11));
        assertTrue(pending.expired(12));
        assertFalse(pending.expired(8));
        assertTrue(pending.expired(7));
        assertFalse(pending.blocks("rev", world, -1, 70, 2, 10));
        assertTrue(pending.matches("rev", world, -1, 70, 2));
        assertFalse(pending.matches("new", world, -1, 70, 2));
        assertFalse(pending.matches("rev", UUID.randomUUID(), -1, 70, 2));
        assertFalse(pending.matches("rev", world, -1, 71, 2));
        assertTrue(dig.canStart("rev", world, -1, 70, 2, instance, 11));
        assertTrue(dig.arrivedDuring(pending));
        assertFalse(dig.arrivedDuring(pending.close(9)));
        val lastInTime = new BlockDigProgress("rev", world, request, 11);
        assertTrue(lastInTime.arrivedDuring(pending));
        assertTrue(lastInTime.canStart("rev", world, -1, 70, 2, instance, 12));
        assertFalse(new BlockDigProgress("rev", world, request, 12).arrivedDuring(pending));
        assertFalse(new BlockDigProgress("rev", world, request, 7).arrivedDuring(pending));
        assertFalse(new BlockDigProgress("old", world, request, 9).arrivedDuring(pending));
        assertEquals(0, dig.start().step());
        assertEquals(1, dig.sample(0.5f, 0.5).step());
    }

    @Test
    void abortOrRejectionDiscardsLateRepliesWithoutExtendingTheRetryDeadline() {
        val pending = new BlockDigProgress.Window("rev", world, -1, 70, 2, 7, false);
        val aborted = pending.close(9);
        assertTrue(aborted.blocks("rev", world, -1, 70, 2, 10));
        assertTrue(aborted.blocks("rev", world, -1, 70, 2, 12));
        assertFalse(aborted.blocks("rev", world, -1, 71, 2, 10));
        assertFalse(aborted.blocks("next", world, -1, 70, 2, 10));
        assertSame(aborted, aborted.close(12));
        assertFalse(aborted.blocks("rev", world, -1, 70, 2, 13));
        assertEquals(0, dig.end().step());
        assertFalse(dig.canStart("rev", world, -1, 70, 2, instance, 13));
        assertFalse(dig.supersededBy("rev", 4));
        val next = new BlockDigProgress("rev", world,
            new BlockDig(request.dimension(), -1, 70, 2, instance, 5, 0, Phase.HOLD, 0), 13);
        assertTrue(next.canStart("rev", world, -1, 70, 2, instance, 13));
        assertFalse(next.matches("rev", world, request));
        assertEquals(0, next.start().step());
    }

    @Test
    void onlyOneRecentHoldCanMatchTheNativeStart() {
        assertNull(dig.sample(1, 2));
        assertFalse(dig.confirm(1));
        assertFalse(dig.matches("old", world, request));
        assertFalse(dig.matches("rev", UUID.randomUUID(), request));
        assertFalse(dig.matches("rev", world, new BlockDig("minecraft:the_nether", -1, 70, 2, instance, 4, 0, Phase.HOLD, 0)));
        assertFalse(dig.matches("rev", world, new BlockDig(request.dimension(), -1, 70, 2, instance, 3, 0, Phase.HOLD, 0)));
        assertFalse(dig.matches("rev", world, new BlockDig(request.dimension(), -1, 70, 2, UUID.randomUUID(), 4, 0, Phase.HOLD, 0)));
        assertFalse(dig.matches("rev", world, new BlockDig(request.dimension(), -1, 71, 2, instance, 4, 0, Phase.HOLD, 0)));
        assertTrue(dig.matches("rev", world, request));
        assertFalse(dig.canStart("rev", world, -1, 70, 2, instance, 14));
        assertFalse(dig.canStart("rev", world, -1, 70, 2, instance, 9));
        assertFalse(dig.canStart("rev", world, -1, 70, 2, UUID.randomUUID(), 11));
        assertFalse(dig.canStart("old", world, -1, 70, 2, instance, 11));
        assertTrue(dig.canStart("rev", world, -1, 70, 2, instance, 13));
        assertFalse(dig.supersededBy("rev", 3));
        assertFalse(dig.supersededBy("rev", 4));
        assertTrue(dig.supersededBy("rev", 5));
        assertTrue(dig.supersededBy("next", 1));
        assertEquals(Phase.END, dig.end().phase());
        assertNull(dig.end());
        assertFalse(dig.canStart("rev", world, -1, 70, 2, instance, 12));
        assertFalse(dig.supersededBy("rev", 4));
    }

    @Test
    void samplesUseTheCurrentBreakSpeedAndOnlyTheFinalResponseCanSettle() {
        assertEquals(0, dig.start().step());
        assertFalse(dig.canStart("rev", world, -1, 70, 2, instance, 11));
        assertFalse(dig.confirm(1));
        assertEquals(0.25, dig.sample(0.5f, 0.5).progress());
        assertEquals(0.375, dig.sample(0.25f, 0.5).progress());
        assertFalse(dig.confirm(2));
        assertEquals(0.75, dig.sample(0.75f, 0.5).progress());
        val ready = dig.sample(1f, 0.5);
        assertEquals(Phase.READY, ready.phase());
        assertEquals(4, ready.step());
        assertEquals(1.0, ready.progress());
        assertNull(dig.sample(1, 2));
        assertEquals(4, dig.step());
        assertFalse(dig.confirm(3));
        assertFalse(dig.confirm(5));
        assertTrue(dig.confirm(4));
        assertFalse(dig.confirm(4));
        assertEquals(4, dig.end().step());
        assertFalse(dig.confirm(4));
    }

    @Test
    void slowAndFastStoneUseNativeSamplesAndFiniteDoubleMultipliers() {
        for (double multiplier : new double[]{0.5, 2, Double.MAX_VALUE}) {
            val test = new BlockDigProgress("rev", world, request, 0);
            test.start();
            int expected = multiplier == 0.5 ? 15 : multiplier == 2 ? 4 : 1;
            for (int i = 1; i < expected; i++) {
                val update = test.sample(6f / 1.5f / 30f, multiplier);
                if (update != null) assertEquals(Phase.PROGRESS, update.phase());
            }
            val ready = test.sample(6f / 1.5f / 30f, multiplier);
            assertEquals(Phase.READY, ready.phase());
            assertEquals(expected, ready.step());
        }
    }

    @Test
    void onlyAnIssuedNewProgressStepCanRefreshTheHoldTimeout() {
        dig.start();
        assertEquals(1, dig.sample(0.0001f, 0.5).step());
        for (int i = 2; i <= 4; i++) assertNull(dig.sample(0.0001f, 0.5));
        assertEquals(5, dig.sample(0.0001f, 0.5).step());
        assertFalse(dig.hold(0));
        assertFalse(dig.hold(3));
        assertFalse(dig.hold(6));
        assertTrue(dig.hold(1));
        assertFalse(dig.hold(1));
        assertTrue(dig.hold(5));
        for (int i = 0; i < 20; i++) {
            assertFalse(dig.hold(5));
            assertFalse(dig.timedOut());
        }
        assertTrue(dig.timedOut());
    }

    @Test
    void readyIsNotAnAuthorizationAndCannotBeKeptAliveByOldHolds() {
        dig.start();
        assertEquals(1, dig.sample(0.25f, 2).step());
        val ready = dig.sample(0.25f, 2);
        assertEquals(Phase.READY, ready.phase());
        assertFalse(dig.hold(1));
        assertFalse(dig.hold(ready.step()));
        for (int i = 0; i < 20; i++) assertFalse(dig.timedOut());
        assertTrue(dig.timedOut());
        assertEquals(2, dig.end().step());
        assertFalse(dig.confirm(ready.step()));
    }
}
