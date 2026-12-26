package pers.neige.engine.client.gui.overlay;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class HudSurfaceTest {
    @Test void onlyOneOwnerAndReleaseIsIdempotent() throws Exception {
        String id = "quick-overlay-test";
        java.util.function.Function<OverlayInstance, HudSurface> factory = instance -> null;
        var old = HudSurface.register(id, factory);
        try {
            assertThrows(IllegalStateException.class, () -> HudSurface.register(id, session -> null));
        } finally {
            old.close();
        }
        try (var current = HudSurface.register(id, factory)) {
            old.close();
            assertTrue(HudSurfaces.REGISTRY.containsKey(id));
        }
        assertFalse(HudSurfaces.REGISTRY.containsKey(id));
        assertThrows(IllegalArgumentException.class, () -> HudSurface.register(" ", instance -> null));
    }
}
