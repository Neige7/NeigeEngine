package pers.neige.engine.client.effect.block;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.BlockSpeedSnapshot;
import pers.neige.engine.common.network.BlockSpeedSnapshot.Entry;

import static org.junit.jupiter.api.Assertions.*;

class BlockSpeedIndexTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private final @NonNull BlockSpeedIndex<Object> index = new BlockSpeedIndex<>();
    private final @NonNull Object chunk = new Object();
    private final @NonNull Entry stone = new Entry(-1, 80, 0, new UUID(1, 2));

    private static @NonNull BlockSpeedSnapshot packet(long sequence, @NonNull Entry... entries) {
        return new BlockSpeedSnapshot(WORLD, -1, 0, sequence, List.of(entries));
    }

    @Test
    void samePositionAndCarrierDoNotMakeAnOldInstanceOrChunkValid() {
        assertTrue(index.accept(packet(1, stone), chunk));
        assertEquals(stone.instanceId(), index.find(WORLD, -1, 80, 0, chunk));
        assertNull(index.find(WORLD, -2, 80, 0, chunk));
        assertNull(index.find("minecraft:the_end", -1, 80, 0, chunk));
        assertNull(index.find(WORLD, -1, 80, 0, new Object()));
        val replacement = new Entry(-1, 80, 0, new UUID(1, 3));
        assertTrue(index.accept(packet(4, replacement), chunk));
        assertFalse(index.accept(packet(3, stone), chunk));
        assertFalse(index.accept(packet(4), chunk));
        assertEquals(1, index.size());
        assertEquals(replacement.instanceId(), index.find(WORLD, -1, 80, 0, chunk));
        assertTrue(index.accept(packet(5), chunk));
        assertFalse(index.accept(packet(4, stone), chunk));
        assertEquals(0, index.size());
        assertNull(index.find(WORLD, -1, 80, 0, chunk));
    }

    @Test
    void chunkAndWorldUnloadReleaseOwnersWithoutResettingTheSessionSequence() {
        assertTrue(index.accept(packet(1, stone), chunk));
        val other = new Object();
        assertTrue(index.accept(packet(2, stone), other));
        index.unload(WORLD, -1, 0, chunk);
        assertEquals(1, index.size());
        for (int i = 0; i < 20; i++) index.checkOwners(c -> c == chunk);
        assertEquals(0, index.size());
        assertFalse(index.accept(packet(2, stone), chunk));
        assertTrue(index.accept(packet(3, stone), null));
        assertEquals(0, index.size());
        assertTrue(index.accept(packet(4, stone), chunk));
        index.unload(WORLD, -1, 0, chunk);
        assertEquals(0, index.size());
        assertTrue(index.accept(packet(5, stone), chunk));
        index.clear(false);
        assertEquals(0, index.size());
        assertFalse(index.accept(packet(5, stone), chunk));
        index.clear(true);
        assertTrue(index.accept(packet(1, stone), chunk));
    }

    @Test
    void speedRegistrationsDoNotCompeteWithEachOtherForModelSlots() {
        for (int cx = 0; cx < 33; cx++) {
            val entries = new ArrayList<Entry>();
            for (int i = 0; i < 128; i++) entries.add(new Entry(cx * 16, i, 0, new UUID(cx, i)));
            assertTrue(index.accept(new BlockSpeedSnapshot(WORLD, cx, 0, cx + 1, entries), new Object()));
        }
        assertEquals(4224, index.size());
        assertTrue(index.accept(packet(40), chunk));
        for (int i = 0; i < 8192; i++) {
            assertTrue(index.accept(new BlockSpeedSnapshot(WORLD, i + 40, 0, i + 41, List.of()), null));
        }
        assertFalse(index.accept(packet(39, stone), chunk));
        assertTrue(index.accept(new BlockSpeedSnapshot(WORLD, 0, 0, 2, List.of()), chunk));
        assertEquals(4096, index.size());
    }
}
