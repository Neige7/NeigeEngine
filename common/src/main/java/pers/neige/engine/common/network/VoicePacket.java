package pers.neige.engine.common.network;

import java.nio.ByteBuffer;
import java.nio.charset.StandardCharsets;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** A 50 ms frame or a control message. The enclosing guiId carries the negotiated revision. */
public record VoicePacket(byte kind, long membership, long sequence, @Nullable byte[] pcm, @NonNull String group) {
    public static final byte JOIN = 1, LEAVE = 2, MUTE = 3, UNMUTE = 4, FRAME = 5, ACK = 6;
    public static final byte JOIN_GROUP = 7, DENIED = 8;
    public static final int SAMPLE_RATE = 16_000, FRAME_BYTES = SAMPLE_RATE * 2 / 20;
    private static final int HEADER = 17;
    private static final @NonNull Pattern GROUP_ID = Pattern.compile("[a-z0-9_-]{1,32}");

    public VoicePacket(byte kind, long membership, long sequence, @Nullable byte[] pcm) {
        this(kind, membership, sequence, pcm, "");
    }

    public static boolean validGroup(@NonNull String id) {
        return !"nearby".equals(id) && GROUP_ID.matcher(id).matches();
    }

    public @NonNull byte[] encode() {
        if (kind == JOIN_GROUP && !validGroup(group)) throw new IllegalArgumentException("Invalid voice group");
        val data = ByteBuffer.allocate(HEADER + (kind == JOIN_GROUP ? group.length() : pcm == null ? 0 : FRAME_BYTES));
        data.put(kind).putLong(membership).putLong(sequence);
        if (kind == JOIN_GROUP) data.put(group.getBytes(StandardCharsets.US_ASCII));
        else if (pcm != null) data.put(pcm);
        return data.array();
    }

    public static @Nullable VoicePacket decode(@NonNull byte[] data) {
        if (data.length < HEADER) return null;
        val buffer = ByteBuffer.wrap(data);
        val kind = buffer.get();
        if (kind < JOIN || kind > DENIED) return null;
        if (kind == JOIN_GROUP) {
            if (data.length <= HEADER || data.length > HEADER + 32) return null;
        } else if (data.length != HEADER + (kind == FRAME ? FRAME_BYTES : 0)) return null;
        val membership = buffer.getLong();
        val sequence = buffer.getLong();
        if (membership <= 0 || sequence <= 0) return null;
        if (kind == JOIN_GROUP) {
            val group = new String(data, HEADER, data.length - HEADER, StandardCharsets.US_ASCII);
            return validGroup(group) ? new VoicePacket(kind, membership, sequence, null, group) : null;
        }
        val pcm = kind == FRAME ? new byte[FRAME_BYTES] : null;
        if (pcm != null) buffer.get(pcm);
        return new VoicePacket(kind, membership, sequence, pcm);
    }
}
