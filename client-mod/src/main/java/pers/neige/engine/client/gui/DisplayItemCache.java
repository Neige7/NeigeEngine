package pers.neige.engine.client.gui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;

/** Cache results (including bad packets) only while the registry owner is unchanged. */
final class DisplayItemCache<T> {
    interface Decoder<T> {
        T read(ByteArrayInputStream bytes) throws IOException;
    }

    private record Entry<T>(String encoded, T value) {}
    private final Map<String, Entry<T>> entries = new LinkedHashMap<>(16, 0.75f, true);
    private Object owner;

    void clear() {
        owner = null;
        entries.clear();
    }

    T get(Object level, String key, String encoded, T empty, Decoder<T> decoder) {
        if (level != owner) {
            clear();
            owner = level;
        }
        if (level == null || key == null || key.length() > 64 || encoded == null
            || encoded.length() > SurfaceItems.MAX_ENCODED || encoded.isBlank()) {
            entries.remove(key);
            return empty;
        }
        var prior = entries.get(key);
        if (prior != null && prior.encoded.equals(encoded)) return prior.value;
        T result;
        try {
            result = decoder.read(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)));
        } catch (IOException | RuntimeException invalid) {
            result = empty;
        }
        if (prior == null && entries.size() >= 128) entries.remove(entries.keySet().iterator().next());
        entries.put(key, new Entry<>(encoded, result));
        return result;
    }
}
