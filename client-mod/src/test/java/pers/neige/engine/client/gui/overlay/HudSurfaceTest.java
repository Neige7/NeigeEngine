package pers.neige.engine.client.gui.overlay;
import static org.junit.jupiter.api.Assertions.*;
import org.junit.jupiter.api.Test;

class HudSurfaceTest {
    @Test void onlyOneOwnerAndReleaseIsIdempotent() throws Exception {
        String id = "quick-overlay-test";
        var old = HudSurface.register(id, instance -> null);
        try {
            assertThrows(IllegalStateException.class, () -> HudSurface.register(id, session -> null));
        } finally {
            old.close();
        }
        try (var current = HudSurface.register(id, instance -> null)) {
            old.close();
            assertTrue(HudSurfaces.REGISTRY.containsKey(id));
        }
        assertFalse(HudSurfaces.REGISTRY.containsKey(id));
        assertThrows(IllegalArgumentException.class, () -> HudSurface.register(" ", instance -> null));
    }
}
