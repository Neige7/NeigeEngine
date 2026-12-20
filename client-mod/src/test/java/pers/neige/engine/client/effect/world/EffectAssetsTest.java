package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Set;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

/** Exercise the real cache without loading any game or rendering classes. */
final class EffectAssetsTest {
    private record Token(int id) {}

    private final @NonNull Token first = new Token(1);
    private final @NonNull Token next = new Token(1);
    private final @NonNull Token old = new Token(2);
    private final @NonNull Token replacement = new Token(2);
    private final @NonNull List<Token> released = new ArrayList<>();
    private final @NonNull Set<Token> retired = Collections.newSetFromMap(new IdentityHashMap<>());
    private final @NonNull EffectAssets<Token, Token> assets = new EffectAssets<>(owner -> !retired.contains(owner));

    @Test
    void stopKeepsCacheAndSharedObjectUntilItsLastRootOrChildCloses() {
        assets.put("root", first, old, released::add);
        assets.put("cue", first, old, released::add);
        val root = assets.retain(old);
        val child = assets.retain(old);
        assertSame(root, child);
        root.drop();
        assets.drain();
        assertSame(old, assets.get("root"));
        assets.removeIf(value -> value == old);
        assets.drain();
        assertTrue(released.isEmpty());
        child.drop();
        assets.drain();
        assets.clear();
        assets.afterFrame();
        assertEquals(List.of(old), released);
        assertTrue(child.released());
    }

    @Test
    void failedRefreshKeepsOldInstanceAndASecondRefreshCanReuseTheObject() {
        assets.put("id", first, old, released::add);
        val playing = assets.retain(old);
        assets.clear();
        // The new factory succeeded but a clip or attachment failed validation.
        assets.put("id", first, replacement, released::add);
        assets.drain();
        assertFalse(playing.released());
        assertTrue(released.isEmpty());
        assets.clear();
        assets.put("id", first, old, released::add);
        playing.drop();
        assets.drain();
        assertEquals(1, released.size());
        assertSame(replacement, released.getFirst());
        assets.clear();
        assets.drain();
        assertSame(old, released.getLast());
        assertEquals(2, released.size());
    }

    @Test
    void pendingReleaseCanBeReacquiredBeforeTheFrameEnds() {
        assets.put("id", first, old, released::add);
        val running = assets.retain(old);
        assets.extracting();
        assets.clear();
        running.drop();
        assets.drain();
        assertFalse(running.released());
        assets.put("other", first, old, released::add);
        assets.afterFrame();
        assertTrue(released.isEmpty());
        assets.extracting();
        assets.clear();
        assets.drain();
        assertFalse(running.released());
        assets.afterFrame();
        assertTrue(running.released());
        assertEquals(List.of(old), released);
    }

    @Test
    void unregisterDuringDrawLeavesExtractedFrameValidUntilTheSafePoint() {
        assets.put("id", first, old, released::add);
        val frame = assets.retain(old);
        assets.extracting();
        retired.add(first);
        assets.retire();
        frame.drop();
        assets.put("id", next, replacement, released::add);
        assets.drain();
        assertTrue(frame.retired());
        assertFalse(frame.released());
        assertTrue(released.isEmpty());
        assets.afterFrame();
        assertTrue(frame.released());
        assertSame(old, released.getFirst());
        assertSame(replacement, assets.get("id"));
        assets.afterFrame();
        assertEquals(1, released.size());
    }

    @Test
    void reregistrationBeforeSweepReplacesNeitherOldOwnershipNorNewPlayback() {
        assets.put("id", first, old, released::add);
        val playing = assets.retain(old);
        retired.add(first);
        assertNull(assets.get("id"));
        assertThrows(IllegalArgumentException.class, () -> assets.put("id", next, old, released::add));
        assets.put("id", next, replacement, released::add);
        assets.retire();
        assertTrue(playing.retired());
        playing.drop();
        assets.drain();
        assertSame(replacement, assets.get("id"));
        assertEquals(1, released.size());
        assertSame(old, released.getFirst());
    }

    @Test
    void lateLoadAfterUnregisterNeverOverwritesTheNewRegistration() {
        retired.add(first);
        assets.put("id", next, replacement, released::add);
        assertThrows(IllegalStateException.class, () -> assets.put("id", first, old, released::add));
        assets.drain();
        assertSame(replacement, assets.get("id"));
        assertEquals(1, released.size());
        assertSame(old, released.getFirst());
    }

    @Test
    void releaseCanReenterAndFailWithoutInterruptingTheBatch() {
        val other = new Token(3);
        assets.put("a", first, old, value -> {
            released.add(value);
            retired.add(next);
            assets.retire();
            assets.drain();
            throw new IllegalStateException("injected failure");
        });
        assets.put("b", first, replacement, released::add);
        assets.put("c", next, other, released::add);
        val a = assets.retain(old);
        val b = assets.retain(replacement);
        retired.add(first);
        assets.retire();
        a.drop();
        b.drop();
        assets.drain();
        assertEquals(2, released.size());
        assertSame(old, released.getFirst());
        assertSame(replacement, released.getLast());
        assets.drain();
        assertEquals(3, released.size());
        assertSame(other, released.getLast());
    }

    @Test
    void legacyRegistrationsKeepTheirUnmanagedCache() {
        assets.put("legacy", first, old, null);
        assertNull(assets.retain(old));
        retired.add(first);
        assets.retire();
        assertSame(old, assets.get("legacy"));
        assets.clear();
        assertNull(assets.get("legacy"));
    }
}
