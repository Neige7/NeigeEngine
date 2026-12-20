package pers.neige.engine.utils.index.item.legacy;

import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.locks.ReentrantReadWriteLock;
import java.util.regex.Pattern;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.bukkit.inventory.ItemStack;
import org.bukkit.inventory.meta.ItemMeta;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.utils.condition.item.ItemSource;
import pers.neige.engine.utils.index.item.legacy.owner.ItemOwner;

/** Exact and short-text item index retained from NeigeUtils with modern ItemStack semantics. */
@NoArgsConstructor
public class LegacyItemIndex<K, V extends ItemOwner> {
    private static final @NonNull Pattern COLOR_PATTERN = Pattern.compile("§(#[0-9a-fA-F]{6}|.)?");
    private final @NonNull ReentrantReadWriteLock lock = new ReentrantReadWriteLock();
    private final @NonNull Map<K, V> values = new HashMap<>();
    private final @NonNull Map<Snapshot, Set<K>> exact = new HashMap<>();
    private final @NonNull Map<String, Set<K>> names = new HashMap<>();
    private final @NonNull Map<String, Set<K>> lore = new HashMap<>();

    public LegacyItemIndex(@NonNull Map<K, V> values) { putAll(values); }

    public @Nullable V get(@NonNull K key) {
        lock.readLock().lock();
        try { return this.values.get(key); } finally { lock.readLock().unlock(); }
    }

    public @NonNull Set<K> search(@NonNull ItemStack itemStack) {
        lock.readLock().lock();
        try { return immutable(exact.get(new Snapshot(itemStack))); }
        finally { lock.readLock().unlock(); }
    }

    public @NonNull Set<K> searchByName(@NonNull String text) {
        validateSearchText(text);
        return searchText(text, names);
    }

    public @NonNull Set<K> searchByLore(@NonNull String text) {
        validateSearchText(text);
        return searchText(text, lore);
    }

    public @NonNull Set<K> searchText(@NonNull String text) {
        validateSearchText(text);
        lock.readLock().lock();
        try {
            Set<K> result = new HashSet<>(searchInternal(text, names));
            result.addAll(searchInternal(text, lore));
            return Collections.unmodifiableSet(result);
        } finally { lock.readLock().unlock(); }
    }

    public @Nullable V put(@NonNull K key, @NonNull V value) {
        lock.writeLock().lock();
        try {
            final @Nullable V old = values.put(key, value);
            if (old != null) removeIndexes(key, old);
            addIndexes(key, value);
            return old;
        } finally { lock.writeLock().unlock(); }
    }

    public void putAll(@NonNull Map<K, V> values) { values.forEach(this::put); }

    public @Nullable V remove(@NonNull K key) {
        lock.writeLock().lock();
        try {
            final @Nullable V old = values.remove(key);
            if (old != null) removeIndexes(key, old);
            return old;
        } finally { lock.writeLock().unlock(); }
    }

    private void addIndexes(@NonNull K key, @NonNull V owner) {
        val stack = owner.getItemStack();
        exact.computeIfAbsent(new Snapshot(stack), ignored -> new HashSet<>()).add(key);
        val source = new ItemSource.ItemStackSource(stack);
        val name = source.getName();
        if (name != null) addText(key, name, names);
        for (val line : source.getLore()) addText(key, line, lore);
    }

    private void removeIndexes(@NonNull K key, @NonNull V owner) {
        Snapshot snapshot = new Snapshot(owner.getItemStack());
        removeFrom(exact, snapshot, key);
        val source = new ItemSource.ItemStackSource(owner.getItemStack());
        val name = source.getName();
        if (name != null) removeText(key, name, names);
        for (val line : source.getLore()) removeText(key, line, lore);
    }

    private static <K> void addText(@NonNull K key, @NonNull String text, @NonNull Map<String, Set<K>> index) {
        for (val gram : grams(stripColor(text))) index.computeIfAbsent(gram, ignored -> new HashSet<>()).add(key);
    }

    private static <K> void removeText(@NonNull K key, @NonNull String text, @NonNull Map<String, Set<K>> index) {
        for (val gram : grams(stripColor(text))) removeFrom(index, gram, key);
    }

    private static <T, V> void removeFrom(@NonNull Map<T, Set<V>> index, @NonNull T key, @NonNull V value) {
        final @Nullable Set<V> values = index.get(key);
        if (values == null) return;
        values.remove(value);
        if (values.isEmpty()) index.remove(key);
    }

    private static <K> @NonNull Set<K> searchText(@NonNull String text, @NonNull Map<String, Set<K>> index) {
        return Collections.unmodifiableSet(searchInternal(text, index));
    }

    private static <K> @NonNull Set<K> searchInternal(@NonNull String text, @NonNull Map<String, Set<K>> index) {
        @Nullable Set<K> result = null;
        for (val gram : grams(stripColor(text))) {
            final @Nullable Set<K> values = index.get(gram);
            if (values == null) return Collections.emptySet();
            if (result == null) result = new HashSet<>(values);
            else result.retainAll(values);
            if (result.isEmpty()) return result;
        }
        return result == null ? Collections.emptySet() : result;
    }

    private static void validateSearchText(@NonNull String text) {
        val length = text.length();
        if (length < 2 || length > 8) {
            throw new IllegalArgumentException(
                "检索文本长度应介于 2 到 8 之间, 当前长度为 " + length
            );
        }
    }

    private static <K> @NonNull Set<K> immutable(@Nullable Set<K> values) {
        return values == null ? Collections.emptySet() : Collections.unmodifiableSet(new HashSet<>(values));
    }

    private static @NonNull Set<String> grams(@NonNull String value) {
        if (value.length() < 2) return Collections.emptySet();
        Set<String> result = new HashSet<>();
        for (int index = 0; index + 1 < value.length(); index++) result.add(value.substring(index, index + 2));
        return result;
    }

    private static @NonNull String stripColor(@Nullable String value) { return value == null ? "" : COLOR_PATTERN.matcher(value).replaceAll(""); }

    private static final class Snapshot {
        private final @NonNull ItemStack stack;
        private final int hash;
        private Snapshot(@NonNull ItemStack source) {
            stack = source.clone();
            stack.setAmount(1);
            hash = 31 * stack.getType().hashCode() + (stack.getItemMeta() == null ? 0 : stack.getItemMeta().hashCode());
        }
        @Override public int hashCode() { return hash; }
        @Override public boolean equals(@Nullable Object other) {
            return other instanceof Snapshot snapshot && stack.isSimilar(snapshot.stack);
        }
    }
}
