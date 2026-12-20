package pers.neige.engine.common.nbt;

import java.lang.reflect.Array;
import java.util.Arrays;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/**
 * A small, dependency-free NBT-like value used by both sides of the engine.
 * It deliberately does not depend on Paper or Minecraft classes so the wire
 * model can be shared by the server plugin and the NeoForge mod.
 */
public final class NbtTag {
    @Getter
    public enum Type {
        BYTE(1),
        INT(3),
        LONG(4),
        DOUBLE(6),
        BYTE_ARRAY(7),
        STRING(8),
        LIST(9),
        COMPOUND(10);

        private final int id;

        Type(int id) {
            this.id = id;
        }

        int id() {
            return id;
        }

        @NonNull
        static Type fromId(int id) {
            for (Type type : values()) {
                if (type.id == id) return type;
            }
            throw new IllegalArgumentException("Unknown NBT type: " + id);
        }
    }

    @Getter
    @NonNull
    final Type type;
    @Getter
    @NonNull
    final Object value;

    private NbtTag(@NonNull Type type, @NonNull Object value) {
        this.type = type;
        this.value = value;
    }

    @NonNull
    public static NbtTag of(@Nullable Object value) {
        if (value == null) return string("");
        if (value instanceof NbtTag tag) return tag;
        if (value instanceof Boolean booleanValue) return byteValue(booleanValue ? 1 : 0);
        if (value instanceof byte[] bytes) return byteArray(bytes);
        if (value instanceof Byte || value instanceof Short || value instanceof Integer) {
            return integer(((Number) value).intValue());
        }
        if (value instanceof Long) return longValue((Long) value);
        if (value instanceof Float || value instanceof Double) {
            return doubleValue(((Number) value).doubleValue());
        }
        if (value instanceof Character || value instanceof CharSequence) {
            return string(String.valueOf(value));
        }
        if (value instanceof Map<?, ?> map) return compound(NbtCompound.fromMap(map));
        if (value instanceof Iterable<?> iterable) return list(NbtList.fromIterable(iterable));
        if (value.getClass().isArray()) {
            val list = new NbtList();
            for (int index = 0; index < Array.getLength(value); index++) {
                list.add(Array.get(value, index));
            }
            return list(list);
        }
        return string(String.valueOf(value));
    }

    @NonNull
    public static NbtTag byteValue(int value) {
        return new NbtTag(Type.BYTE, (byte) value);
    }

    @NonNull
    public static NbtTag integer(int value) {
        return new NbtTag(Type.INT, value);
    }

    @NonNull
    public static NbtTag longValue(long value) {
        return new NbtTag(Type.LONG, value);
    }

    @NonNull
    public static NbtTag doubleValue(double value) {
        return new NbtTag(Type.DOUBLE, value);
    }

    @NonNull
    public static NbtTag byteArray(@Nullable byte[] value) {
        return new NbtTag(Type.BYTE_ARRAY, value == null ? new byte[0] : Arrays.copyOf(value, value.length));
    }

    @NonNull
    public static NbtTag string(@Nullable String value) {
        return new NbtTag(Type.STRING, value == null ? "" : value);
    }

    @NonNull
    public static NbtTag list(@Nullable NbtList value) {
        return new NbtTag(Type.LIST, value == null ? new NbtList() : value);
    }

    @NonNull
    public static NbtTag compound(@Nullable NbtCompound value) {
        return new NbtTag(Type.COMPOUND, value == null ? new NbtCompound() : value);
    }

    @NonNull
    public Type type() {
        return type;
    }

    @NonNull
    public Object value() {
        return value;
    }

    @NonNull
    public Object toJava() {
        return switch (type) {
            case BYTE -> ((Byte) value) != 0;
            case INT, LONG, DOUBLE, STRING -> value;
            case BYTE_ARRAY -> Arrays.copyOf((byte[]) value, ((byte[]) value).length);
            case LIST -> ((NbtList) value).toJava();
            case COMPOUND -> ((NbtCompound) value).toJava();
        };
    }

    public int asInt(int fallback) {
        if (type == Type.BYTE) return ((Byte) value).intValue();
        if (type == Type.INT) return (Integer) value;
        if (type == Type.LONG) return ((Long) value).intValue();
        if (type == Type.DOUBLE) return ((Double) value).intValue();
        try {
            return Integer.parseInt(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public long asLong(long fallback) {
        if (type == Type.BYTE) return ((Byte) value).longValue();
        if (type == Type.INT) return ((Integer) value).longValue();
        if (type == Type.LONG) return (Long) value;
        if (type == Type.DOUBLE) return ((Double) value).longValue();
        try {
            return Long.parseLong(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    public double asDouble(double fallback) {
        if (type == Type.BYTE) return ((Byte) value).doubleValue();
        if (type == Type.INT) return ((Integer) value).doubleValue();
        if (type == Type.LONG) return ((Long) value).doubleValue();
        if (type == Type.DOUBLE) return (Double) value;
        try {
            return Double.parseDouble(String.valueOf(value));
        } catch (NumberFormatException ignored) {
            return fallback;
        }
    }

    @Nullable
    public String asString(@Nullable String fallback) {
        return value == null ? fallback : String.valueOf(value);
    }

    public boolean asBoolean(boolean fallback) {
        if (type == Type.BYTE) return ((Byte) value) != 0;
        if (type == Type.STRING) {
            if ("true".equalsIgnoreCase((String) value)) return true;
            if ("false".equalsIgnoreCase((String) value)) return false;
        }
        return fallback;
    }

    public static boolean equivalent(@Nullable Object first, @Nullable Object second) {
        if (first instanceof byte[] left && second instanceof byte[] right) return Arrays.equals(left, right);
        if (first instanceof Number left && second instanceof Number right) {
            return Double.compare(left.doubleValue(), right.doubleValue()) == 0;
        }
        return java.util.Objects.deepEquals(first, second);
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof NbtTag tag && type == tag.type
            && (value instanceof byte[] left && tag.value instanceof byte[] right
                ? Arrays.equals(left, right) : java.util.Objects.equals(value, tag.value));
    }

    @Override
    public int hashCode() {
        return 31 * type.hashCode() + (value instanceof byte[] bytes ? Arrays.hashCode(bytes) : java.util.Objects.hashCode(value));
    }
}
