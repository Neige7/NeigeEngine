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
import pers.neige.engine.common.network.BlockModelSnapshot.Entry;
import static org.junit.jupiter.api.Assertions.*;

class BlockModelSnapshotTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private static final @NonNull UUID ID = new UUID(-1L, Long.MIN_VALUE);

    private static @NonNull BlockModelSnapshot sample() {
        return new BlockModelSnapshot(WORLD, -1, 1, 1, List.of(
            new Entry(-16, -2032, 31, ID, "水晶.旋转", true),
            new Entry(-1, 2031, 16, new UUID(0, 1), "ice", false)));
    }

    private static @NonNull NbtCompound second(@NonNull NbtCompound data) {
        return (NbtCompound) data.getList("entries").get(1).value();
    }

    @Test
    void completeAndEmptySnapshotsKeepTheirSequenceAndWorld() throws IOException {
        val first = sample();
        val clear = new BlockModelSnapshot(WORLD, -1, 1, Long.MAX_VALUE, List.of());
        for (val source : List.of(first, clear)) {
            val data = source.data().putString("revision", "session");
            val packet = GuiPacket.of("block-model-snapshot", "effects", data);
            val wire = GuiPacket.decode(packet.encode()).tag();
            for (val snapshot : List.of(data, wire)) {
                for (val tag : snapshot.getList("entries").values()) assertEquals(NbtTag.Type.COMPOUND, tag.type());
            }
            assertEquals(source, BlockModelSnapshot.read(wire, WORLD));
            assertNull(BlockModelSnapshot.read(wire, "minecraft:the_nether"));
        }
        val copy = new ArrayList<>(first.entries());
        val stable = new BlockModelSnapshot(WORLD, -1, 1, 1, copy);
        copy.clear();
        assertEquals(first, stable);
        assertThrows(UnsupportedOperationException.class, stable.entries()::clear);
        for (val dim : List.of("", "a b", "minecraft:", "a".repeat(32_768))) {
            assertNull(BlockModelSnapshot.read(clear.data().putString("dimension", dim), dim));
        }
        assertNull(BlockModelSnapshot.read(clear.data().putLong("sequence", 0), WORLD));
    }

    @Test
    void missingOrCoercibleFieldsCannotClearOrPartiallyReplaceAChunk() {
        for (val field : List.of("dimension", "chunk-x", "chunk-z", "sequence", "entries")) {
            val data = sample().data();
            data.remove(field);
            assertNull(BlockModelSnapshot.read(data, WORLD), field);
            data.putDouble(field, 1.0);
            assertNull(BlockModelSnapshot.read(data, WORLD), field);
        }
        for (val field : List.of("x", "y", "z", "instance-msb", "instance-lsb", "model", "replace")) {
            val data = sample().data();
            second(data).remove(field);
            assertNull(BlockModelSnapshot.read(data, WORLD), field);
            second(data).putDouble(field, 1.0);
            assertNull(BlockModelSnapshot.read(data, WORLD), field);
        }
        val data = sample().data();
        second(data).putTag("replace", NbtTag.byteValue(2));
        assertNull(BlockModelSnapshot.read(data, WORLD));
        second(data).putString("replace", "true");
        assertNull(BlockModelSnapshot.read(data, WORLD));
        assertNull(BlockModelSnapshot.read(sample().data().putList("entries", NbtList.fromIterable(List.of(1))), WORLD));
    }

    @Test
    void rejectsDuplicatePositionsInstancesInvalidSequencesAndForeignChunks() {
        val duplicate = sample().data();
        second(duplicate).putInt("x", -16).putInt("y", -2032).putInt("z", 31);
        assertNull(BlockModelSnapshot.read(duplicate, WORLD));
        val reused = sample().data();
        second(reused).putLong("instance-msb", ID.getMostSignificantBits()).putLong("instance-lsb", ID.getLeastSignificantBits());
        assertNull(BlockModelSnapshot.read(reused, WORLD));
        for (val seq : List.of(0L, -1L, Long.MIN_VALUE)) {
            assertNull(BlockModelSnapshot.read(sample().data().putLong("sequence", seq), WORLD));
        }
        for (val x : List.of(-17, 0, Integer.MIN_VALUE, Integer.MAX_VALUE)) {
            val bad = sample().data();
            second(bad).putInt("x", x);
            assertNull(BlockModelSnapshot.read(bad, WORLD));
        }
        for (val z : List.of(15, 32)) {
            val bad = sample().data();
            second(bad).putInt("z", z);
            assertNull(BlockModelSnapshot.read(bad, WORLD));
        }
        assertTrue(BlockModelSnapshot.validChunk(-1_875_000, 1_874_999));
        assertTrue(BlockModelSnapshot.validChunk(1_874_999, -1_875_000));
        for (val invalid : List.of(Integer.MIN_VALUE, -1_875_001, 1_875_000, Integer.MAX_VALUE)) {
            assertFalse(BlockModelSnapshot.validChunk(0, invalid));
            assertFalse(BlockModelSnapshot.validChunk(invalid, 0));
            val empty = new BlockModelSnapshot(WORLD, 0, 0, 1, List.of()).data();
            assertNull(BlockModelSnapshot.read(empty.putInt("chunk-z", invalid), WORLD));
            assertThrows(IllegalArgumentException.class, () -> new BlockModelSnapshot(WORLD, invalid, 0, 1, List.of()));
        }
        for (val y : List.of(-2033, 2032)) {
            assertThrows(IllegalArgumentException.class, () -> new Entry(0, y, 0, ID, "stone", false));
        }
        val edges = new Entry(-30_000_000, 0, 29_999_999, ID, "stone", false);
        val valid = new BlockModelSnapshot(WORLD, -1_875_000, 1_874_999, 1, List.of(edges));
        assertEquals(valid, BlockModelSnapshot.read(valid.data(), WORLD));
    }

    @Test
    void invalidModelNamesNeverBecomeRestoreOrAnotherPreset() {
        assertFalse(BlockModelSnapshot.validModel(null));
        for (val invalid : List.of("", "restore", "a b", "a\u00a0b", "\t", "\u3000", "\u007f", "a".repeat(129), "\ud800")) {
            assertFalse(BlockModelSnapshot.validModel(invalid));
            val data = sample().data();
            second(data).putString("model", invalid);
            assertNull(BlockModelSnapshot.read(data, WORLD));
        }
        assertTrue(BlockModelSnapshot.validModel("Restore"));
        assertTrue(BlockModelSnapshot.validModel("😀".repeat(64)));
    }

    @Test
    void fullSnapshotWithMaximumUtf8IdentifiersFitsOneClientboundPacket() throws IOException {
        assertEquals(128, BlockModelSnapshot.MAX_ENTRIES);
        val dimension = "a:" + "b".repeat(Short.MAX_VALUE - 2);
        val entries = new ArrayList<Entry>();
        for (int i = 0; i < BlockModelSnapshot.MAX_ENTRIES; i++) {
            entries.add(new Entry(0, i, 0, new UUID(1, i), "石".repeat(128), true));
        }
        val snapshot = new BlockModelSnapshot(dimension, 0, 0, 1, entries);
        val data = snapshot.data().putString("revision", ID.toString());
        val encoded = GuiPacket.of("block-model-snapshot", "effects", data).encode();
        assertEquals(92_949, encoded.length); // Includes the envelope and revision, below 96 KiB.
        assertEquals(snapshot, BlockModelSnapshot.read(GuiPacket.decode(encoded).tag(), dimension));
        entries.add(new Entry(0, 128, 0, ID, "stone", false));
        assertThrows(IllegalArgumentException.class, () -> new BlockModelSnapshot(dimension, 0, 0, 1, entries));
        data.getList("entries").addTag(data.getList("entries").get(0));
        assertNull(BlockModelSnapshot.read(data, dimension));
    }
}
