package pers.neige.engine.client.effect.input;

import java.nio.file.Path;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import static org.junit.jupiter.api.Assertions.*;

class KeyProfileTest {
    private static @NonNull KeyProfile profile(@NonNull Path root, @NonNull String host, @NonNull String name) {
        val profile = new KeyProfile(root, host, name, key -> key.matches("[a-z]"));
        profile.entries.put("main", new KeyProfile.Entry("k", 0, true, "K", "Test"));
        profile.entries.put("other", new KeyProfile.Entry("l", 0, true, "L", "Test"));
        profile.entries.put("fixed", new KeyProfile.Entry("n", 1, false, "N", "Test"));
        return profile;
    }

    @Test
    void resetAndReservedDefaults(@TempDir @NonNull Path root) {
        val keys = profile(root, "host", "main");
        assertEquals("default", keys.load());
        assertEquals("invalid", keys.bind("main", "bogus"));
        assertEquals("fixed", keys.bind("fixed", "a"));
        assertEquals("unknown", keys.bind("bad", "a"));
        assertEquals("conflict", keys.bind("main", "l"));
        assertEquals("ok", keys.bind("main", "n"));
        assertEquals("conflict", keys.bind("other", "k"));
        assertEquals("conflict", keys.bind("other", "n"));
        assertEquals("ok", keys.bind("other", "a"));
        assertEquals("ok", keys.bind("main", null));
        val next = profile(root, "HOST", "main");
        assertEquals("loaded", next.load());
        assertEquals("k", next.current("main"));
        assertEquals("a", next.current("other"));
    }

    @Test
    void isolateServerAndGroupAndPreferNewDefaults(@TempDir @NonNull Path root) {
        val first = profile(root, "one", "main");
        assertEquals("ok", first.bind("main", "x"));
        assertEquals("default", profile(root, "two", "main").load());
        assertEquals("default", profile(root, "one", "different").load());
        val changed = profile(root, "one", "main");
        changed.entries.put("new", new KeyProfile.Entry("x", 0, false, "X", "Test"));
        assertEquals("fallback", changed.load());
        assertEquals("k", changed.current("main"));
        val again = profile(root, "one", "main");
        assertEquals("loaded", again.load());
        assertEquals("x", again.current("main"));
    }
}
