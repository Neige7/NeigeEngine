package pers.neige.engine.legacy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.ArrayList;
import java.util.Arrays;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class PluginFramesTest {
    @Test void unfragmentedMessagesAreIdenticalAndLargerOnesReassembleInOrder() throws Exception {
        var receiver = new PluginFrames();
        for (int size : new int[] { 128, 32766, 32767, 49152, 262341, 1048576 }) {
            var body = new byte[size];
            Arrays.fill(body, (byte) 7);
            var wire = new ArrayList<byte[]>();
            PluginFrames.send(body, wire::add);
            assertTrue(wire.stream().allMatch(frame -> frame.length <= 32766));
            if (size <= 32766) {
                assertEquals(1, wire.size());
                assertSame(body, wire.get(0));
            } else {
                for (int i = 0; i < wire.size() - 1; i++) assertNull(receiver.accept(wire.get(i)));
                assertArrayEquals(body, receiver.accept(wire.get(wire.size() - 1)));
            }
        }
        assertThrows(IllegalArgumentException.class, () -> PluginFrames.send(new byte[1048577], part -> fail()));
    }

    @Test void cannotJoinDifferentMessagesOrSessionsOrAllocateUnboundedBuffers() throws Exception {
        var receiver = new PluginFrames();
        var first = new ArrayList<byte[]>();
        var second = new ArrayList<byte[]>();
        PluginFrames.send(new byte[50000], first::add);
        PluginFrames.send(new byte[50000], second::add);
        assertNull(receiver.accept(first.get(0)));
        assertThrows(IOException.class, () -> receiver.accept(second.get(1)));
        assertThrows(IOException.class, () -> receiver.accept(first.get(1)));
        assertNull(receiver.accept(first.get(0)));
        receiver.reset();
        assertThrows(IOException.class, () -> receiver.accept(first.get(1)));
        assertNull(receiver.accept(first.get(0)));
        assertThrows(IOException.class, () -> receiver.accept(first.get(2)));
        var malformed = first.get(0).clone();
        ByteBuffer.wrap(malformed).putInt(5, Integer.MAX_VALUE);
        assertThrows(IOException.class, () -> receiver.accept(malformed));
        assertThrows(IOException.class, () -> receiver.accept(Arrays.copyOf(first.get(0), 14)));
    }
}
