package pers.neige.engine.common.network;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Shared plugin-message envelope. Voice uses fixed binary frames, other messages use compact binary NBT. */
public record GuiPacket(String kind, String guiId, byte[] data) {
    private static final int MAX_BYTES = 8 * 1024 * 1024;

    public GuiPacket(@Nullable String kind, @Nullable String guiId, @Nullable byte[] data) {
        this.kind = kind == null ? "" : kind;
        this.guiId = guiId == null ? "" : guiId;
        this.data = data == null ? new byte[0] : Arrays.copyOf(data, data.length);
        if (this.data.length > MAX_BYTES) throw new IllegalArgumentException("GUI packet is too large");
    }

    @Override
    @NonNull
    public String kind() {
        return kind;
    }

    @Override
    @NonNull
    public String guiId() {
        return guiId;
    }

    @Override
    @NonNull
    public byte[] data() {
        return data;
    }

    @NonNull
    public static GuiPacket of(@Nullable String kind, @Nullable String guiId, @Nullable NbtCompound data) {
        return new GuiPacket(kind, guiId, NbtCodec.encode(data));
    }

    @NonNull
    public NbtCompound tag() throws IOException {
        return NbtCodec.decode(data);
    }

    @NonNull
    public byte[] encode() throws IOException {
        val bytes = new ByteArrayOutputStream(data.length + kind.length() + guiId.length() + 16);
        val output = new DataOutputStream(bytes);
        writeUtf(output, kind);
        writeUtf(output, guiId);
        writeVarInt(output, data.length);
        output.write(data);
        output.flush();
        return bytes.toByteArray();
    }

    @NonNull
    public static GuiPacket decode(@Nullable byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > MAX_BYTES + 2 * 1024 * 1024) {
            throw new IOException("Invalid GUI packet length");
        }
        val input = new DataInputStream(new ByteArrayInputStream(bytes));
        val kind = readUtf(input);
        val guiId = readUtf(input);
        val length = readVarInt(input);
        if (length < 0 || length > MAX_BYTES) throw new IOException("Invalid GUI packet data length");
        val data = input.readNBytes(length);
        if (data.length != length || input.available() != 0) throw new IOException("Truncated GUI packet");
        return new GuiPacket(kind, guiId, data);
    }

    private static void writeUtf(@NonNull DataOutputStream output, @NonNull String value) throws IOException {
        val bytes = value.getBytes(StandardCharsets.UTF_8);
        writeVarInt(output, bytes.length);
        output.write(bytes);
    }

    @NonNull
    private static String readUtf(@NonNull DataInputStream input) throws IOException {
        int length = readVarInt(input);
        if (length < 0 || length > MAX_BYTES) throw new IOException("Invalid GUI packet string length");
        val bytes = input.readNBytes(length);
        if (bytes.length != length) throw new IOException("Truncated GUI packet string");
        return new String(bytes, StandardCharsets.UTF_8);
    }

    private static void writeVarInt(DataOutputStream output, int value) throws IOException {
        while ((value & -128) != 0) {
            output.writeByte(value & 127 | 128);
            value >>>= 7;
        }
        output.writeByte(value);
    }

    private static int readVarInt(DataInputStream input) throws IOException {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int value = input.readUnsignedByte();
            result |= (value & 127) << shift;
            if ((value & 128) == 0) return result;
        }
        throw new IOException("Invalid GUI packet VarInt");
    }
}
