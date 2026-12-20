package pers.neige.engine.client.effect.world;

import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;
import pers.neige.engine.client.effect.EffectAsset;

class EffectFactoriesTest {
    private static final @NonNull EffectAsset.Factory FIRST = preset -> { throw new AssertionError("Unexpected load"); };
    private static final @NonNull EffectAsset.Factory SECOND = preset -> { throw new AssertionError("Unexpected replacement"); };
    private static final @NonNull Consumer<Object> RELEASE = value -> fail("Registration ran the release callback");

    @Test
    void rejectsBlankAndBuiltInNamesWithoutChangingDispatch() {
        val factories = new EffectFactories(FIRST, FIRST, FIRST);
        for (val type : List.of("", "  ", "\t", "\u3000", "camera", "sound", "trail", "shockwave", "gif", "screen", "environment")) {
            assertThrows(IllegalArgumentException.class, () -> factories.register(type, SECOND), type);
            assertThrows(IllegalArgumentException.class, () -> factories.register(type, SECOND, RELEASE), type);
            assertNull(factories.get(type), type);
        }
        for (val type : List.of("model", "particle", "sprite")) {
            assertThrows(IllegalArgumentException.class, () -> factories.register(type, SECOND), type);
            assertThrows(IllegalArgumentException.class, () -> factories.register(type, SECOND, RELEASE), type);
            assertSame(FIRST, factories.get(type).factory(), type);
            assertNull(factories.get(type).onRelease());
        }
        assertFalse(factories.takeRetired());
    }

    @Test
    void duplicateRegistrationKeepsFirstFactoryAndExactCase() {
        val factories = new EffectFactories(FIRST, FIRST, FIRST);
        factories.register("example-quad", FIRST);
        assertThrows(IllegalArgumentException.class, () -> factories.register("example-quad", SECOND));
        assertThrows(IllegalArgumentException.class, () -> factories.register("example-quad", SECOND, RELEASE));
        assertSame(FIRST, factories.get("example-quad").factory());
        factories.register("Example-Quad", SECOND);
        assertSame(SECOND, factories.get("Example-Quad").factory());
        assertSame(FIRST, factories.get("example-quad").factory());
    }

    @Test
    void staleHandleCannotRemoveAnIdenticalRegistrationBeforeTheNextSweep() {
        val factories = new EffectFactories(FIRST, FIRST, FIRST);
        val remove = factories.register("quad", FIRST, RELEASE);
        val original = factories.get("quad");
        assertSame(FIRST, original.factory());
        assertSame(RELEASE, original.onRelease());
        assertThrows(IllegalArgumentException.class, () -> factories.register("quad", SECOND));
        assertThrows(IllegalArgumentException.class, () -> factories.register("quad", SECOND, RELEASE));
        assertTrue(factories.isCurrent(original));
        assertFalse(factories.takeRetired());
        remove.run();
        assertNull(factories.get("quad"));
        val removeAgain = factories.register("quad", FIRST, RELEASE);
        val replacement = factories.get("quad");
        assertNotSame(original, replacement);
        remove.run();
        assertTrue(factories.takeRetired());
        assertFalse(factories.isCurrent(original));
        assertTrue(factories.isCurrent(replacement));
        remove.run();
        assertFalse(factories.takeRetired());
        removeAgain.run();
        assertTrue(factories.takeRetired());
        factories.register("quad", SECOND);
        removeAgain.run();
        assertSame(SECOND, factories.get("quad").factory());
        assertFalse(factories.takeRetired());
    }

    @Test
    void arbitraryThreadRemovalsCoalesceWithoutCallingTheFactoryOrReleaser() throws Exception {
        val factories = new EffectFactories(FIRST, FIRST, FIRST);
        val remove = factories.register("first", FIRST, RELEASE);
        val another = factories.register("second", FIRST, RELEASE);
        val keep = factories.get("model");
        CompletableFuture.allOf(CompletableFuture.runAsync(remove), CompletableFuture.runAsync(another),
            CompletableFuture.runAsync(remove)).get(5, TimeUnit.SECONDS);
        assertTrue(factories.takeRetired());
        assertFalse(factories.takeRetired());
        assertNull(factories.get("first"));
        assertNull(factories.get("second"));
        assertTrue(factories.isCurrent(keep));
    }
}
