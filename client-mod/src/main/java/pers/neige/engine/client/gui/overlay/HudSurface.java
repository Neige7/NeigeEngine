package pers.neige.engine.client.gui.overlay;

import pers.neige.engine.client.internal.Registration;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import org.jetbrains.annotations.Nullable;

/**
 * A local layout for one named HUD, owned by the current overlay session.
 * Factories are installed by the client. No server input is interpreted as executable code.
 * HUDs never receive focus, participate in container input or override world overlays.
 */
public interface HudSurface extends AutoCloseable {
    static AutoCloseable register(String id, Function<OverlayInstance, HudSurface> factory) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("empty HUD id");
        Objects.requireNonNull(factory);
        if (HudSurfaces.REGISTRY.putIfAbsent(id, factory) != null)
            throw new IllegalStateException("HUD surface already registered: " + id);
        return new Registration(() -> HudSurfaces.REGISTRY.remove(id, factory));
    }
    void drawHud(GuiGraphicsExtractor graphics, float partialTick);
    /** Called only by an opt-in client while a compatible pointer UI is already open. */
    default boolean pointer(double x, double y, int button) { return false; }
    default boolean scroll(double x, double y, double amount) { return false; }
    @Override default void close() { }
}

final class HudSurfaces {
    static final Map<String, Function<OverlayInstance, HudSurface>> REGISTRY = new ConcurrentHashMap<>();
    private HudSurfaces() {}
    static @Nullable HudSurface open(OverlayInstance session) {
        var factory = REGISTRY.get(session.guiId());
        return factory == null ? null : factory.apply(session);
    }
}
