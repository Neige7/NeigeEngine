package pers.neige.engine.common.network;

import java.io.IOException;
import java.util.List;
import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockDig.Phase;
import static org.junit.jupiter.api.Assertions.*;

class BlockDigTest {
    private static final @NonNull String WORLD = "minecraft:overworld";
    private static final @NonNull UUID ID = new UUID(1, -1);

    private static @NonNull BlockDig message(long attempt, int step, @NonNull Phase phase, double progress) {
        return new BlockDig(WORLD, -30_000_000, 2031, 29_999_999, ID, attempt, step, phase, progress);
    }

    private static @NonNull NbtCompound wire(@NonNull BlockDig message) throws IOException {
        val data = message.data().putString("revision", ID.toString());
        return GuiPacket.decode(GuiPacket.of("block-dig", "effects", data).encode()).tag();
    }

    @Test
    void onlyTheServerReportsProgressAndOnlyTheClientCanRequestCompletion() throws IOException {
        for (val request : List.of(message(1, 0, Phase.HOLD, 0), message(1, 2, Phase.HOLD, 0),
            message(1, 0, Phase.ABORT, 0), message(1, 2, Phase.ABORT, 0), message(2, 3, Phase.FINISH, 0))) {
            val data = wire(request);
            assertEquals(request, BlockDig.readClient(data, WORLD));
            assertNull(BlockDig.readServer(data, WORLD));
            assertNull(BlockDig.readClient(data, "minecraft:the_end"));
        }
        for (val state : List.of(message(1, 0, Phase.START, 0), message(1, 1, Phase.PROGRESS, 0.25),
            message(1, 2, Phase.END, 0), message(2, 3, Phase.READY, 1), message(2, 3, Phase.END, 0))) {
            val data = wire(state);
            assertEquals(state, BlockDig.readServer(data, WORLD));
            assertNull(BlockDig.readClient(data, WORLD));
            assertNull(BlockDig.readServer(data, "minecraft:the_end"));
        }
    }

    @Test
    void repeatedPressesAtTheSameInstanceKeepDifferentAttemptNumbers() throws IOException {
        val stale = message(1, 3, Phase.READY, 1);
        val current = message(Long.MAX_VALUE, 3, Phase.READY, 1);
        assertEquals(1L, BlockDig.readServer(wire(stale), WORLD).attempt());
        assertEquals(Long.MAX_VALUE, BlockDig.readServer(wire(current), WORLD).attempt());
        val finish = message(current.attempt(), current.step(), Phase.FINISH, 0);
        assertEquals(finish, BlockDig.readClient(wire(finish), WORLD));
        assertNotEquals(stale.attempt(), finish.attempt());
    }

    @Test
    void rejectMalformedFieldsInsteadOfSupplyingDefaults() {
        val hold = message(1, 0, Phase.HOLD, 0);
        for (val field : List.of("dimension", "x", "y", "z", "instance-msb", "instance-lsb",
            "attempt", "step", "phase", "progress")) {
            val data = hold.data();
            val original = data.remove(field);
            assertNull(BlockDig.readClient(data, WORLD), field);
            if (original.value() instanceof Integer value) data.putLong(field, value);
            else data.putInt(field, 0);
            assertNull(BlockDig.readClient(data, WORLD), field);
        }
        assertNull(BlockDig.readClient(hold.data().putString("phase", "hold"), WORLD));
        assertNull(BlockDig.readClient(hold.data().putString("phase", "UNKNOWN"), WORLD));
        assertNull(BlockDig.readClient(hold.data().putInt("x", -30_000_001), WORLD));
        assertNull(BlockDig.readClient(hold.data().putInt("z", 30_000_000), WORLD));
        assertNull(BlockDig.readClient(hold.data().putInt("y", 2032), WORLD));
        assertNull(BlockDig.readClient(hold.data().putInt("revision", 1), WORLD));
        assertNull(BlockDig.readClient(hold.data().putString("revision", ""), WORLD));
        assertNull(BlockDig.readClient(hold.data().putDouble("speed", 100), WORLD));
        assertNull(BlockDig.readClient(hold.data().putLong("attempt", 0), WORLD));
        assertNull(BlockDig.readClient(hold.data().putLong("attempt", -1), WORLD));
    }

    @Test
    void stepsAndProgressMustMatchThePhase() {
        for (val phase : Phase.values()) {
            assertThrows(IllegalArgumentException.class, () -> message(1, -1, phase, 0));
        }
        assertThrows(IllegalArgumentException.class, () -> message(1, 0, Phase.FINISH, 0));
        assertThrows(IllegalArgumentException.class, () -> message(1, 1, Phase.START, 0));
        assertThrows(IllegalArgumentException.class, () -> message(1, 0, Phase.PROGRESS, 0.5));
        assertThrows(IllegalArgumentException.class, () -> message(1, 0, Phase.READY, 1));
        assertThrows(IllegalArgumentException.class, () -> message(1, 1, Phase.READY, 0.9));
        for (val value : List.of(-0.1, 1.0, 1.1, Double.NaN, Double.POSITIVE_INFINITY, Double.NEGATIVE_INFINITY)) {
            val data = message(1, 2, Phase.PROGRESS, 0.5).data().putDouble("progress", value);
            assertNull(BlockDig.readServer(data, WORLD));
        }
        for (val phase : List.of(Phase.HOLD, Phase.FINISH, Phase.ABORT)) {
            assertNull(BlockDig.readClient(message(1, 1, phase, 0).data().putDouble("progress", 1), WORLD));
        }
    }

    @Test
    void completionFitsTheServerboundCustomPayloadLimit() throws IOException {
        val dimension = "a".repeat(32_000);
        val finish = new BlockDig(dimension, 0, 0, 0, ID, Long.MAX_VALUE, Integer.MAX_VALUE, Phase.FINISH, 0);
        val data = finish.data().putString("revision", ID.toString());
        val encoded = GuiPacket.of("block-dig", "effects", data).encode();
        assertEquals(32_207, encoded.length);
        assertTrue(encoded.length <= 32_767);
        assertEquals(finish, BlockDig.readClient(GuiPacket.decode(encoded).tag(), dimension));
        val tooLong = dimension + "a";
        assertNull(BlockDig.readClient(data.putString("dimension", tooLong), tooLong));
    }
}
