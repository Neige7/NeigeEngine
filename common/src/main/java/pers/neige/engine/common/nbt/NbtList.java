package pers.neige.engine.common.nbt;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class NbtList {
    @NonNull
    private final List<NbtTag> values = new ArrayList<>();

    @NonNull
    public static NbtList fromIterable(@NonNull Iterable<?> source) {
        val result = new NbtList();
        for (Object value : source) result.add(value);
        return result;
    }

    public void add(@Nullable Object value) {
        values.add(NbtTag.of(value));
    }

    public void addTag(@Nullable NbtTag value) {
        values.add(value == null ? NbtTag.string("") : value);
    }

    public int size() {
        return values.size();
    }

    @NonNull
    public NbtTag get(int index) {
        return values.get(index);
    }

    @NonNull
    public List<NbtTag> values() {
        return Collections.unmodifiableList(values);
    }

    @NonNull
    public List<Object> toJava() {
        val result = new ArrayList<Object>(values.size());
        for (NbtTag value : values) result.add(value.toJava());
        return result;
    }

    @Override
    public boolean equals(@Nullable Object other) {
        return other instanceof NbtList list && values.equals(list.values);
    }

    @Override
    public int hashCode() {
        return values.hashCode();
    }
}
