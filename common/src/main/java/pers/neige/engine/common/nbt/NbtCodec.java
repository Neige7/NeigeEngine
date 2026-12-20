package pers.neige.engine.common.nbt;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.EOFException;
import java.io.IOException;
import java.util.zip.GZIPInputStream;
import java.util.zip.GZIPOutputStream;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Binary codec for the shared compact NBT-like tree. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class NbtCodec {
    public static final int MAX_BYTES = 8 * 1024 * 1024;
    private static final int MAX_DEPTH = 64;

    @NonNull
    public static byte[] encode(@Nullable NbtCompound compound) {
        try {
            val bytes = new ByteArrayOutputStream();
            val output = new DataOutputStream(bytes);
            writeCompound(output, compound == null ? new NbtCompound() : compound, 0);
            output.flush();
            return bytes.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException("Unable to encode NBT", error);
        }
    }

    @NonNull
    public static NbtCompound decode(@Nullable byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > MAX_BYTES) throw new IOException("Invalid NBT payload length");
        val input = new DataInputStream(new ByteArrayInputStream(bytes));
        val result = readCompound(input, 0);
        if (input.available() != 0) throw new IOException("Trailing bytes after NBT compound");
        return result;
    }

    @NonNull
    public static byte[] encodeCompressed(@Nullable NbtCompound compound) {
        try {
            val bytes = new ByteArrayOutputStream();
            try (GZIPOutputStream gzip = new GZIPOutputStream(bytes)) {
                gzip.write(encode(compound));
            }
            return bytes.toByteArray();
        } catch (IOException error) {
            throw new IllegalStateException("Unable to compress NBT", error);
        }
    }

    @NonNull
    public static NbtCompound decodeCompressed(@Nullable byte[] bytes) throws IOException {
        if (bytes == null || bytes.length > MAX_BYTES) throw new IOException("Invalid compressed NBT payload length");
        try (GZIPInputStream gzip = new GZIPInputStream(new ByteArrayInputStream(bytes))) {
            return decode(gzip.readAllBytes());
        }
    }

    private static void writeCompound(@NonNull DataOutputStream output, @NonNull NbtCompound compound, int depth)
        throws IOException {
        requireDepth(depth);
        for (val entry : compound.values().entrySet()) {
            val tag = entry.getValue();
            output.writeByte(tag.type().id());
            writeUtf(output, entry.getKey());
            writePayload(output, tag, depth + 1);
        }
        output.writeByte(0);
    }

    private static void writePayload(@NonNull DataOutputStream output, @NonNull NbtTag tag, int depth)
        throws IOException {
        requireDepth(depth);
        switch (tag.type()) {
            case BYTE -> output.writeByte((Byte) tag.value());
            case INT -> output.writeInt((Integer) tag.value());
            case LONG -> output.writeLong((Long) tag.value());
            case DOUBLE -> output.writeDouble((Double) tag.value());
            case BYTE_ARRAY -> {
                val bytes = (byte[]) tag.value();
                writeVarInt(output, bytes.length);
                output.write(bytes);
            }
            case STRING -> writeUtf(output, (String) tag.value());
            case LIST -> {
                val list = (NbtList) tag.value();
                output.writeByte(list.size() == 0 ? 0 : list.get(0).type().id());
                writeVarInt(output, list.size());
                for (NbtTag value : list.values()) {
                    if (list.size() > 0 && value.type() != list.get(0).type()) {
                        throw new IOException("NBT lists must contain one tag type");
                    }
                    writePayload(output, value, depth + 1);
                }
            }
            case COMPOUND -> writeCompound(output, (NbtCompound) tag.value(), depth + 1);
        }
    }

    @NonNull
    private static NbtCompound readCompound(@NonNull DataInputStream input, int depth) throws IOException {
        requireDepth(depth);
        val result = new NbtCompound();
        while (true) {
            int typeId;
            try {
                typeId = input.readUnsignedByte();
            } catch (EOFException error) {
                throw new IOException("Truncated NBT compound", error);
            }
            if (typeId == 0) return result;
            val key = readUtf(input);
            result.putTag(key, readPayload(input, NbtTag.Type.fromId(typeId), depth + 1));
        }
    }

    @NonNull
    private static NbtTag readPayload(@NonNull DataInputStream input, @NonNull NbtTag.Type type, int depth)
        throws IOException {
        requireDepth(depth);
        return switch (type) {
            case BYTE -> NbtTag.byteValue(input.readByte());
            case INT -> NbtTag.integer(input.readInt());
            case LONG -> NbtTag.longValue(input.readLong());
            case DOUBLE -> NbtTag.doubleValue(input.readDouble());
            case BYTE_ARRAY -> {
                int length = readVarInt(input);
                if (length < 0 || length > MAX_BYTES) throw new IOException("Invalid NBT byte array length");
                val bytes = input.readNBytes(length);
                if (bytes.length != length) throw new IOException("Truncated NBT byte array");
                yield NbtTag.byteArray(bytes);
            }
            case STRING -> NbtTag.string(readUtf(input));
            case LIST -> {
                int elementTypeId = input.readUnsignedByte();
                int size = readVarInt(input);
                if (size < 0 || size > MAX_BYTES) throw new IOException("Invalid NBT list length");
                val list = new NbtList();
                if (size == 0) yield NbtTag.list(list);
                val elementType = NbtTag.Type.fromId(elementTypeId);
                for (int index = 0; index < size; index++) {
                    list.addTag(readPayload(input, elementType, depth + 1));
                }
                yield NbtTag.list(list);
            }
            case COMPOUND -> NbtTag.compound(readCompound(input, depth + 1));
        };
    }

    private static void writeUtf(@NonNull DataOutputStream output, @NonNull String value) throws IOException {
        val bytes = value.getBytes(java.nio.charset.StandardCharsets.UTF_8);
        if (bytes.length > MAX_BYTES) throw new IOException("NBT string is too large");
        writeVarInt(output, bytes.length);
        output.write(bytes);
    }

    @NonNull
    private static String readUtf(@NonNull DataInputStream input) throws IOException {
        int length = readVarInt(input);
        if (length < 0 || length > MAX_BYTES) throw new IOException("Invalid NBT string length");
        val bytes = input.readNBytes(length);
        if (bytes.length != length) throw new IOException("Truncated NBT string");
        return new String(bytes, java.nio.charset.StandardCharsets.UTF_8);
    }

    private static void writeVarInt(@NonNull DataOutputStream output, int value) throws IOException {
        while ((value & -128) != 0) {
            output.writeByte(value & 127 | 128);
            value >>>= 7;
        }
        output.writeByte(value);
    }

    private static int readVarInt(@NonNull DataInputStream input) throws IOException {
        int result = 0;
        for (int shift = 0; shift < 35; shift += 7) {
            int value = input.readUnsignedByte();
            result |= (value & 127) << shift;
            if ((value & 128) == 0) return result;
        }
        throw new IOException("Invalid NBT VarInt");
    }

    private static void requireDepth(int depth) throws IOException {
        if (depth > MAX_DEPTH) throw new IOException("NBT nesting is too deep");
    }
}
