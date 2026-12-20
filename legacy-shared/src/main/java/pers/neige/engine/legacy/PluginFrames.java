package pers.neige.engine.legacy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Paper 1.20.1 enforces 32766 bytes per message. A zero kind length marks a continuation frame. */
public final class PluginFrames {
    public static final int LIMIT = 32766;
    public static final int MAX_PACKET = 1024 * 1024;
    private static final int PART = 24 * 1024;
    private static final int HEADER = 1 + Integer.BYTES * 3;
    private static final @NonNull AtomicInteger IDS = new AtomicInteger();
    private byte @Nullable [] pending;
    private int id, position;

    public static void send(byte @NonNull [] packet, @NonNull Consumer<byte[]> output) {
        if (packet.length <= LIMIT) {
            output.accept(packet);
            return;
        }
        if (packet.length > MAX_PACKET) throw new IllegalArgumentException("Engine payload exceeds 1 MiB");
        int serial = IDS.incrementAndGet();
        for (int offset = 0; offset < packet.length; offset += PART) {
            int size = Math.min(PART, packet.length - offset);
            val buffer = ByteBuffer.allocate(HEADER + size);
            buffer.put((byte) 0).putInt(serial).putInt(packet.length).putInt(offset).put(packet, offset, size);
            output.accept(buffer.array());
        }
    }

    public void reset() {
        pending = null;
        position = 0;
    }

    /** The server emits all parts consecutively on the player's thread, in TCP order. */
    public byte @Nullable [] accept(byte @NonNull [] frame) throws IOException {
        try {
            if (frame.length <= HEADER || frame[0] != 0) throw new IOException("Invalid frame header");
            val input = ByteBuffer.wrap(frame);
            input.get();
            int serial = input.getInt(), length = input.getInt(), offset = input.getInt();
            if (length <= LIMIT || length > MAX_PACKET || offset < 0 || offset >= length
                || input.remaining() != Math.min(PART, length - offset)) throw new IOException("Invalid frame size");
            if (offset == 0) {
                id = serial;
                pending = new byte[length];
                position = 0;
            }
            if (pending == null || id != serial || length != pending.length || offset != position) {
                throw new IOException("Out-of-order frame");
            }
            int size = input.remaining();
            input.get(pending, position, size);
            position += size;
            if (position != length) return null;
            val result = pending;
            reset();
            return result;
        } catch (IOException invalid) {
            reset();
            throw invalid;
        }
    }
}
