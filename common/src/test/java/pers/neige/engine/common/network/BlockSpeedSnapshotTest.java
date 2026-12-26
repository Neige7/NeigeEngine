package pers.neige.engine.common.network;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.NbtTag;
import pers.neige.engine.common.network.BlockSpeedSnapshot.Entry;
import static org.junit.jupiter.api.Assertions.*;

class BlockSpeedSnapshotTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private static final @NonNull Entry STONE = new Entry(-16, -2032, 31, new UUID(-1, Long.MIN_VALUE));

    private static @NonNull NbtCompound second(@NonNull NbtCompound data) {
        return (NbtCompound) data.getList("entries").get(1).value();
    }

    @Test
    void speedDoesNotRequireAClientModelOrChangeTheOldBits() {
        assertEquals(8, ClientCapabilities.CUSTOM_BLOCK_SPEED);
        assertEquals(255, ClientCapabilities.SUPPORTED_EXTRA);
        assertFalse(ClientCapabilities.supportsExtra(7, ClientCapabilities.CUSTOM_BLOCK_SPEED));
        assertTrue(ClientCapabilities.supportsExtra(8, ClientCapabilities.CUSTOM_BLOCK_SPEED));
        assertFalse(ClientCapabilities.supportsExtra(8, ClientCapabilities.CUSTOM_BLOCK_MODELS));
    }

    @Test
    void modelFreeEntriesAndWithdrawalsRoundTripWithTheSameInstance() throws IOException {
        val entries = new ArrayList<>(List.of(STONE));
        val first = new BlockSpeedSnapshot(WORLD, -1, 1, 8, entries);
        entries.clear();
        assertEquals(List.of(STONE), first.entries());
        assertThrows(UnsupportedOperationException.class, first.entries()::clear);
        val clear = new BlockSpeedSnapshot(WORLD, -1, 1, Long.MAX_VALUE, List.of());
        for (val snapshot : List.of(first, clear)) {
            val data = snapshot.data().putString("revision", STONE.instanceId().toString());
            val wire = GuiPacket.decode(GuiPacket.of("block-speed-snapshot", "effects", data).encode()).tag();
            for (val tag : wire.getList("entries").values()) {
                assertEquals(NbtTag.Type.COMPOUND, tag.type());
                assertEquals(5, ((NbtCompound) tag.value()).values().size());
            }
            assertEquals(snapshot, BlockSpeedSnapshot.read(wire, WORLD));
            assertNull(BlockSpeedSnapshot.read(wire, "minecraft:the_end"));
        }
    }

    @Test
    void malformedSnapshotCannotWithdrawOrPartiallyPublishEntries() {
        val neighbor = new Entry(-1, 2031, 16, new UUID(0, 1));
        val source = new BlockSpeedSnapshot(WORLD, -1, 1, 1, List.of(STONE, neighbor));
        for (val field : List.of("dimension", "chunk-x", "chunk-z", "sequence", "entries")) {
            val data = source.data();
            data.remove(field);
            assertNull(BlockSpeedSnapshot.read(data, WORLD));
            assertNull(BlockSpeedSnapshot.read(data.putDouble(field, 1), WORLD));
        }
        for (val field : List.of("x", "y", "z", "instance-msb", "instance-lsb")) {
            val data = source.data();
            val item = second(data);
            item.remove(field);
            assertNull(BlockSpeedSnapshot.read(data, WORLD));
            item.putDouble(field, 1);
            assertNull(BlockSpeedSnapshot.read(data, WORLD));
        }
        val duplicate = source.data();
        second(duplicate).putInt("x", -16).putInt("y", -2032).putInt("z", 31);
        assertNull(BlockSpeedSnapshot.read(duplicate, WORLD));
        val reused = source.data();
        second(reused).putLong("instance-msb", -1).putLong("instance-lsb", Long.MIN_VALUE);
        assertNull(BlockSpeedSnapshot.read(reused, WORLD));
        val leaked = source.data();
        second(leaked).putDouble("speed", 2);
        assertNull(BlockSpeedSnapshot.read(leaked, WORLD));
        assertNull(BlockSpeedSnapshot.read(source.data().putList("entries", NbtList.fromIterable(List.of(1))), WORLD));
        assertNull(BlockSpeedSnapshot.read(source.data().putInt("chunk-x", 0), WORLD));
        assertNull(BlockSpeedSnapshot.read(source.data().putLong("sequence", 0), WORLD));
        assertNull(BlockSpeedSnapshot.read(source.data().putDouble("speed", 1), WORLD));
        assertFalse(BlockSpeedSnapshot.validDimension(null));
        for (val dim : List.of("", "a:b:c", "world name", "a".repeat(32_001))) {
            assertNull(BlockSpeedSnapshot.read(source.data().putString("dimension", dim), dim));
        }
        assertThrows(IllegalArgumentException.class, () -> new BlockSpeedSnapshot(WORLD, -1_875_001, 0, 1, List.of()));
        assertThrows(IllegalArgumentException.class, () -> new Entry(0, -2033, 0, STONE.instanceId()));
    }

    @Test
    void oneChunkCannotExceedTheWireBudget() throws IOException {
        assertEquals(128, BlockSpeedSnapshot.MAX_ENTRIES);
        val dimension = "a".repeat(32_000);
        val entries = new ArrayList<Entry>();
        for (int i = 0; i < 128; ++i) entries.add(new Entry(-1, i, 16, new UUID(0, i)));
        val snapshot = new BlockSpeedSnapshot(dimension, -1, 1, 1, entries);
        val data = snapshot.data().putString("revision", STONE.instanceId().toString());
        val wire = GuiPacket.of("block-speed-snapshot", "effects", data).encode();
        assertEquals(40_598, wire.length);
        assertTrue(wire.length < 40 * 1024);
        assertEquals(snapshot, BlockSpeedSnapshot.read(GuiPacket.decode(wire).tag(), dimension));
        entries.add(STONE);
        assertThrows(IllegalArgumentException.class, () -> new BlockSpeedSnapshot(dimension, -1, 1, 1, entries));
        data.getList("entries").addTag(data.getList("entries").get(0));
        assertNull(BlockSpeedSnapshot.read(data, dimension));
    }
}
