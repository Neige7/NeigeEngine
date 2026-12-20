package pers.neige.engine.common.nbt;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class NbtCompound {
    @NonNull
    private final Map<String, NbtTag> values = new LinkedHashMap<>();

    @NonNull
    public static NbtCompound fromMap(@NonNull Map<?, ?> source) {
        val result = new NbtCompound();
        for (Map.Entry<?, ?> entry : source.entrySet()) {
            result.put(String.valueOf(entry.getKey()), entry.getValue());
        }
        return result;
    }

    @NonNull
    public NbtCompound put(@NonNull String key, @Nullable Object value) {
        values.put(key, NbtTag.of(value));
        return this;
    }

    @NonNull
    public NbtCompound putTag(@NonNull String key, @Nullable NbtTag value) {
        values.put(key, value == null ? NbtTag.string("") : value);
        return this;
    }

    @NonNull
    public NbtCompound putString(@NonNull String key, @Nullable String value) {
        return putTag(key, NbtTag.string(value));
    }

    @NonNull
    public NbtCompound putInt(@NonNull String key, int value) {
        return putTag(key, NbtTag.integer(value));
    }

    @NonNull
    public NbtCompound putLong(@NonNull String key, long value) {
        return putTag(key, NbtTag.longValue(value));
    }

    @NonNull
    public NbtCompound putDouble(@NonNull String key, double value) {
        return putTag(key, NbtTag.doubleValue(value));
    }

    @NonNull
    public NbtCompound putByteArray(@NonNull String key, @Nullable byte[] value) {
        return putTag(key, NbtTag.byteArray(value));
    }

    @NonNull
    public NbtCompound putBoolean(@NonNull String key, boolean value) {
        return putTag(key, NbtTag.byteValue(value ? 1 : 0));
    }

    @NonNull
    public NbtCompound putCompound(@NonNull String key, @Nullable NbtCompound value) {
        return putTag(key, NbtTag.compound(value));
    }

    @NonNull
    public NbtCompound putList(@NonNull String key, @Nullable NbtList value) {
        return putTag(key, NbtTag.list(value));
    }

    @Nullable
    public NbtTag get(@NonNull String key) {
        return values.get(key);
    }

    public boolean contains(@NonNull String key) {
        return values.containsKey(key);
    }

    @Nullable
    public NbtTag remove(@NonNull String key) {
        return values.remove(key);
    }

    @Nullable
    public String getString(@NonNull String key, @Nullable String fallback) {
        val value = get(key);
        return value == null ? fallback : value.asString(fallback);
    }

    public int getInt(@NonNull String key, int fallback) {
        val value = get(key);
        return value == null ? fallback : value.asInt(fallback);
    }

    public long getLong(@NonNull String key, long fallback) {
        val value = get(key);
        return value == null ? fallback : value.asLong(fallback);
    }

    public double getDouble(@NonNull String key, double fallback) {
        val value = get(key);
        return value == null ? fallback : value.asDouble(fallback);
    }

    @NonNull
    public byte[] getByteArray(@NonNull String key) {
        val value = get(key);
        if (value == null || value.type() != NbtTag.Type.BYTE_ARRAY) return new byte[0];
        val bytes = (byte[]) value.value();
        return java.util.Arrays.copyOf(bytes, bytes.length);
    }

    public boolean getBoolean(@NonNull String key, boolean fallback) {
        val value = get(key);
        return value == null ? fallback : value.asBoolean(fallback);
    }

    @Nullable
    public NbtCompound getCompound(@NonNull String key) {
        val value = get(key);
        return value != null && value.type() == NbtTag.Type.COMPOUND
            ? (NbtCompound) value.value() : null;
    }

    @Nullable
    public NbtList getList(@NonNull String key) {
        val value = get(key);
        return value != null && value.type() == NbtTag.Type.LIST
            ? (NbtList) value.value() : null;
    }

    @NonNull
    public Map<String, NbtTag> values() {
        return Collections.unmodifiableMap(values);
    }

    @NonNull
    public Map<String, Object> toJava() {
        val result = new LinkedHashMap<String, Object>();
        for (Map.Entry<String, NbtTag> entry : values.entrySet()) {
            result.put(entry.getKey(), entry.getValue().toJava());
        }
        return result;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof NbtCompound compound && values.equals(compound.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }
}
