package pers.neige.engine.client.platform;

import java.util.LinkedHashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;

/** Java 17 equivalent of the two sequenced operations used by bounded snapshot caches. */
public final class OrderedMap<K, V> extends LinkedHashMap<K, V> {
    public void putLast(@NonNull K key, @NonNull V value) {
        remove(key);
        put(key, value);
    }

    public Map.@NonNull Entry<K, V> pollFirstEntry() {
        val entries = entrySet().iterator();
        val first = Map.Entry.copyOf(entries.next());
        entries.remove();
        return first;
    }
}
