package pers.neige.engine.client.effect.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.BiPredicate;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.common.network.BlockModelSnapshot.Entry;

import static org.junit.jupiter.api.Assertions.*;

class BlockModelIndexTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private static final @NonNull BiPredicate<Object, Entry> STONE = (owner, entry) -> true;
    private final @NonNull BlockModelIndex<Object> index = new BlockModelIndex<>();
    private final @NonNull Object chunk = new Object();

    private static @NonNull Entry stone(int x, int instance) {
        return new Entry(x, 64, 0, new UUID(x, instance), "crystal", true);
    }

    private static @NonNull BlockModelSnapshot update(int chunkX, long sequence, @NonNull Entry... entries) {
        return new BlockModelSnapshot(WORLD, chunkX, 0, sequence, List.of(entries));
    }

    @Test
    void evictedEmptySnapshotStillRejectsEarlierPlacementsAndDoesNotForgetLoadedOwners() {
        val a = stone(0, 1);
        val b = stone(16, 1);
        assertTrue(index.accept(update(0, 1, a), chunk));
        assertTrue(index.accept(update(1, 5), null));
        for (int x = 2; x < 8200; x++) assertTrue(index.accept(update(x, x + 5), null));
        assertFalse(index.accept(update(1, 4, b), new Object()));
        assertFalse(index.accept(update(0, 1), chunk));
        assertTrue(index.accept(update(0, 2, a), chunk));
        assertTrue(index.accept(update(1, 8205, b), new Object()));
        assertEquals(2, index.select(2, 0, 64, 0, STONE).size());
        index.stop();
        index.resetSequences();
        assertTrue(index.accept(update(1, 1, b), chunk));
    }

    @Test
    void sameDisplayKeepsItsAnimationButAnotherPlacementChunkOrModeDoesNot() {
        val a = stone(1, 1);
        val neighbour = stone(2, 1);
        assertTrue(index.accept(update(0, 1, a, neighbour), chunk));
        val first = index.select(2, 1, 64, 0, STONE).getFirst();
        assertTrue(index.accept(update(0, 2, a, neighbour), chunk));
        assertNull(index.select(2, 1, 64, 0, STONE));
        assertTrue(index.accept(update(0, 3, neighbour, a), chunk));
        assertTrue(first.sameDisplay(index.select(2, 1, 64, 0, STONE).getFirst()));
        assertFalse(first.sameDisplay(new BlockModelIndex.Match<>(chunk, stone(1, 2), 0)));
        assertFalse(first.sameDisplay(new BlockModelIndex.Match<>(new Object(), a, 0)));
        assertFalse(first.sameDisplay(new BlockModelIndex.Match<>(chunk,
            new Entry(1, 64, 0, a.instanceId(), a.model(), false), 0)));
        assertFalse(first.sameDisplay(new BlockModelIndex.Match<>(chunk,
            new Entry(1, 64, 0, a.instanceId(), "guardian", true), 0)));
    }

    @Test
    void manualOverrideRevealsOnlyLatestRegistrationAndLateWithdrawalsCannotRemoveIt() {
        val a = stone(2, 1);
        val b = stone(2, 2);
        index.accept(update(0, 10, a), chunk);
        assertEquals(a, index.select(128, 0, 0, 0, STONE).getFirst().entry());
        index.changed();
        assertTrue(index.select(127, 0, 0, 0, (owner, e) -> false).isEmpty());
        assertTrue(index.accept(update(0, 12, b), chunk));
        assertFalse(index.accept(update(0, 11), chunk));
        assertFalse(index.accept(update(0, 12, a), chunk));
        assertTrue(index.select(127, 0, 0, 0, (owner, e) -> false).isEmpty());
        index.changed();
        assertEquals(b, index.select(128, 0, 0, 0, STONE).getFirst().entry());
        assertTrue(index.accept(update(0, 13), chunk));
        assertFalse(index.accept(update(0, 12, b), chunk));
        assertTrue(index.select(128, 0, 0, 0, STONE).isEmpty());
        assertFalse(index.active());
    }

    @Test
    void unloadedOwnersAndStoppedWorldCannotResurrectFromDelayedPackets() {
        val a = stone(-1, 1);
        val b = stone(0, 2);
        assertTrue(index.accept(update(-1, 40, a), chunk));
        assertTrue(index.accept(update(0, 4, b), new Object()));
        assertEquals(2, index.select(2, 0, 64, 0, STONE).size());
        index.unload(WORLD, -1, 0, chunk);
        assertEquals(b, index.select(2, 0, 64, 0, STONE).getFirst().entry());
        assertFalse(index.accept(update(-1, 39, a), chunk));
        val replacement = new Object();
        assertTrue(index.accept(update(-1, 41, a), replacement));
        index.unload(WORLD, -1, 0, chunk);
        assertSame(replacement, index.select(2, -1, 64, 0, STONE).getFirst().owner());
        index.stop();
        assertFalse(index.active());
        assertFalse(index.accept(update(-1, 41, a), replacement));
        assertTrue(index.accept(update(-1, 42, a), null));
        assertFalse(index.active());
        index.resetSequences();
        assertTrue(index.accept(update(-1, 1, a), replacement));
        assertSame(replacement, index.select(2, -1, 64, 0, STONE).getFirst().owner());
    }

    @Test
    void cacheReplacementWithoutAnUnloadEventReleasesHiddenCandidatesButKeepsSequence() {
        val a = stone(0, 1);
        val b = stone(16, 1);
        index.accept(update(0, 3, a), chunk);
        index.accept(update(1, 2, b), new Object());
        assertTrue(index.select(0, 0, 64, 0, STONE).isEmpty());
        for (int i = 0; i < 20; i++) index.checkOwners(owner -> owner == chunk);
        assertFalse(index.accept(update(1, 1, b), new Object()));
        val displayed = index.select(2, 0, 64, 0, STONE);
        assertEquals(1, displayed.size());
        assertEquals(a, displayed.getFirst().entry());
    }

    @Test
    void predictedAirAndFailedResourcesWithdrawUntilStoneReturnsOrResourcesChange() {
        val a = stone(0, 1);
        val b = stone(1, 1);
        index.accept(update(0, 1, a, b), chunk);
        val pending = index.select(2, 0, 64, 0, (owner, entry) -> {
            if (!entry.equals(a)) return true;
            index.awaitStone();
            return false;
        });
        assertEquals(b, pending.getFirst().entry());
        for (int i = 0; i < 3; i++) assertNull(index.select(2, 0, 64, 0, STONE));
        assertEquals(2, index.select(2, 0, 64, 0, STONE).size());
        index.reject(a);
        assertEquals(b, index.select(2, 0, 64, 0, STONE).getFirst().entry());
        assertNull(index.select(2, 0, 64, 0, STONE));
        index.refresh();
        assertEquals(a, index.select(2, 0, 64, 0, STONE).getFirst().entry());
    }

    private static @NonNull BlockModelSnapshot full(int x, long sequence) {
        val entries = new ArrayList<Entry>();
        for (int y = 127; y >= 0; y--) {
            entries.add(new Entry(x * 16, y, 0, new UUID(x, y + 1), "crystal", true));
        }
        return new BlockModelSnapshot(WORLD, x, 0, sequence, entries);
    }

    @Test
    void saturatedManualAndMobSlotsStayStableThenRefillNearestBlocks() {
        index.accept(full(1, 1), new Object());
        index.accept(full(0, 2), chunk);
        assertEquals(128, index.select(128, 0, 64, 0, STONE).size());
        // 32 automatic mobs claim slots first. One explicit command then displaces another block.
        assertEquals(128, BlockModelIndex.available(true, 128, 0, 128));
        assertEquals(96, index.select(BlockModelIndex.available(false, 128, 32, 96), 0, 64, 0, STONE).size());
        val slots = BlockModelIndex.available(false, 128, 32, 95);
        val remaining = index.select(slots, 0, 64, 0, STONE);
        assertEquals(95, remaining.size());
        assertEquals(0, remaining.getFirst().entry().x());
        assertEquals(64, remaining.getFirst().entry().y());
        for (int i = 0; i < 32; i++) {
            assertEquals(127, BlockModelIndex.available(true, 128, 32, 95));
            assertNull(index.select(slots, 0, 64, 0, STONE));
        }
        assertEquals(16, index.select(slots, 16, 64, 0, STONE).getFirst().entry().x());
        assertTrue(index.select(BlockModelIndex.available(false, 128, 0, 0), 16, 64, 0, STONE).isEmpty());
        assertEquals(128, index.select(BlockModelIndex.available(false, 0, 0, 0), 16, 64, 0, STONE).size());
    }

    @Test
    void identicalSnapshotCanRecoverAfterLocalEvictionWithoutAServerWithdrawal() {
        for (int i = 1; i < 32; i++) assertTrue(index.accept(full(i, i), new Object()));
        val departing = new Object();
        assertTrue(index.accept(full(32, 32), departing));
        val missed = full(0, 33);
        assertFalse(index.accept(missed, chunk));
        assertEquals(16, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
        // The client can lose a different chunk without a model packet or a new revision.
        index.unload(WORLD, 32, 0, departing);
        assertFalse(index.accept(missed, chunk));
        assertEquals(16, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
        val retry = full(0, 34);
        assertEquals(missed.entries(), retry.entries());
        assertTrue(index.accept(retry, chunk));
        assertEquals(0, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
    }

    @Test
    void capacityNeverAdmitsAPartialChunkOrLeavesItsPreviousMask() {
        index.accept(update(0, 1, stone(0, 1)), chunk);
        for (int i = 1; i < 32; i++) assertTrue(index.accept(full(i, 1), new Object()));
        assertTrue(index.accept(update(32, 1, stone(512, 1)), new Object()));
        assertEquals(0, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
        assertFalse(index.accept(full(0, 2), chunk));
        assertFalse(index.accept(update(0, 1, stone(0, 1)), chunk));
        assertEquals(16, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
        assertTrue(index.accept(update(32, 2), null));
        assertTrue(index.accept(full(0, 3), chunk));
        assertEquals(0, index.select(1, 0, 64, 0, STONE).getFirst().entry().x());
    }
}
