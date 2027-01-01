package pers.neige.engine.client.gui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class DisplayItemCacheTest {
    private final DisplayItemCache<String> cache = new DisplayItemCache<>();
    private final Object level = new Object();
    private final AtomicInteger calls = new AtomicInteger();

    private String get(Object owner, String key, String value) {
        return cache.get(owner, key, value, "", bytes -> {
            calls.incrementAndGet();
            String decoded = new String(bytes.readAllBytes(), StandardCharsets.UTF_8);
            if (decoded.equals("broken")) throw new IOException();
            if (decoded.equals("invalid")) throw new IllegalArgumentException();
            return decoded;
        });
    }

    private String encode(String text) {
        return Base64.getEncoder().encodeToString(text.getBytes(StandardCharsets.UTF_8));
    }

    @Test
    void reusesOnlyTheSameValueAndWorldAndClearsOnClose() {
        String first = encode("药水");
        assertEquals("", get(null, "item", first));
        assertEquals(0, calls.get());
        assertEquals("药水", get(level, "item", first));
        assertEquals("药水", get(level, "item", first));
        assertEquals(1, calls.get());
        assertEquals("book", get(level, "item", encode("book")));
        assertEquals("book", get(new Object(), "item", encode("book")));
        assertEquals("", get(null, "item", first));
        assertEquals("药水", get(level, "item", first));
        cache.clear();
        assertEquals("药水", get(level, "item", first));
        assertEquals(5, calls.get());
    }

    @Test
    void invalidUpdatesNeverReuseThePriorImage() {
        String good = encode("a");
        for (String value : new String[]{null, "", " ", "%%%%", encode("broken"), encode("invalid"), "A".repeat(16385)}) {
            assertEquals("a", get(level, "k", good));
            assertEquals("", get(level, "k", value));
        }
        assertEquals(9, calls.get());
        assertEquals(12288, get(level, "k".repeat(64), "YWFh".repeat(4096)).length());
        assertEquals("", get(level, "k".repeat(65), good));
        assertEquals(10, calls.get());
    }

    @Test
    void capsAt128AndKeepsTheMostRecentlyUsedKey() {
        for (int i = 0; i < 128; i++) get(level, "k" + i, "YQ==");
        get(level, "k0", "YQ==");
        get(level, "next", "YQ==");
        get(level, "k0", "YQ==");
        assertEquals(129, calls.get());
        get(level, "k1", "YQ==");
        assertEquals(130, calls.get());
    }
}
