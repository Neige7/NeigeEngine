package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ClipLibraryTest {
    private static JsonObject read(String text) {
        return JsonParser.parseString(text).getAsJsonObject();
    }

    @Test void readsOnceAndHonorsExactNamesAndTransition() {
        var calls = new AtomicInteger();
        var clips = new ClipLibrary(path -> {
            assertEquals("demo:animations/walk.json", path);
            calls.incrementAndGet();
            return read("{animation_length:2,loop:true,smooth_time:85,bones:{}}");
        });
        clips.load(read("""
            {"animations":{"walk@1.8":{"animation_length":1,"bones":{}}},
             "clip-resources":{"walk":"demo:animations/walk.json"},"variable-playback":true}
            """));
        assertEquals(0, calls.get());
        assertNull(clips.get("idle"));
        assertEquals("walk@1.8", clips.playback("walk@1.8").name());
        assertEquals(1f, clips.playback("walk@1.8").rate());
        assertEquals(0, calls.get());
        assertEquals(0.72f, clips.playback("walk@0.72").rate());
        assertSame(clips.get("walk"), clips.get("walk"));
        assertTrue(clips.get("walk").loop());
        assertEquals(1, calls.get());
        assertEquals(1.7f, clips.blend("walk", 0f));
        assertEquals(2f, clips.blend("missing", 2f));
        for (var rate : new String[]{"0", "-1", "NaN", "Infinity", "17", "0.0", " "}) {
            assertThrows(IllegalArgumentException.class, () -> clips.playback("walk@" + rate));
        }
    }

    @Test void rejectsInvalidReferencesWithoutResolvingThem() {
        for (var path : new String[]{"x:animations/../walk.json", "http://a/walk.json", "x:other/walk.json", "x:animations//walk.json"}) {
            var lib = new ClipLibrary(id -> fail("unexpected read"));
            assertThrows(IllegalArgumentException.class, () -> lib.load(read("{\"clip-resources\":{\"xx\":\""+path+"\"}}")));
        }
        var lib = new ClipLibrary(id -> fail("unexpected read"));
        assertEquals("free@2", lib.playback("free@2").name());
        assertThrows(IllegalArgumentException.class, () -> lib.load(read("""
            {"animations":{"x":{"animation_length":1,"bones":{}}},"clip-resources":{"x":"x:animations/a.json"}}
            """)));
    }

    @Test void missingClipIsNotRetriedOnEveryFrame() {
        var calls = new AtomicInteger();
        var lib = new ClipLibrary(path -> {
            calls.incrementAndGet();
            throw new java.io.IOException("missing");
        });
        lib.index(read("""
            {"variable-playback":true,"clip-resources":{"walk@2":"demo:animations/missing.json"}}
            """));
        assertNull(lib.get("walk@2"));
        assertNull(lib.get("walk@2"));
        assertEquals(1, calls.get());
        assertEquals("walk@2", lib.playback("walk@2").name());
    }

    @Test void rejectedIndexNeverLeaksItsFirstReference() {
        var lib = new ClipLibrary(id -> fail("invalid index must not be used"));
        assertThrows(IllegalArgumentException.class, () -> lib.index(read("""
            {"variable-playback":true,
             "clip-resources":{"walk":"demo:animations/walk.json","run":"demo:other/run.json"}}
            """)));
        assertNull(lib.get("walk"));
        assertEquals("walk@2", lib.playback("walk@2").name());
    }
}
