package pers.neige.engine.client.gui;

import pers.neige.engine.client.internal.Registration;

import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Function;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import pers.neige.engine.client.gui.component.GuiBounds;

/**
 * A locally installed client extension may present one specific NE definition
 * using its own layout. The GUI instance, session and declared actions are
 * still owned by NE. Network data never selects a class or supplies executable code.
 * Return null from the factory for unknown connections/definitions.
 */
public interface GuiSurface extends AutoCloseable {
    static AutoCloseable register(String id, Function<GuiScreen, GuiSurface> factory) {
        if (id == null || id.isBlank()) throw new IllegalArgumentException("empty GUI id");
        Objects.requireNonNull(factory);
        if (Surfaces.FACTORIES.putIfAbsent(id, factory) != null)
            throw new IllegalStateException("GUI surface already registered: " + id);
        return new Registration(() -> Surfaces.FACTORIES.remove(id, factory));
    }

    /** Return false to keep the scene and HUD sharp behind a transparent form. */
    default boolean drawDefaultBackground() { return true; }
    void draw(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float partialTick);
    GuiBounds bounds(String id);
    boolean pressed(MouseButtonEvent event, boolean twice);
    default boolean dragged(MouseButtonEvent event, double dx, double dy) { return false; }
    default boolean released(MouseButtonEvent event) { return false; }
    default boolean scrolled(double x, double y, double dx, double dy) { return false; }
    default boolean key(KeyEvent event) { return false; }
    default boolean typed(net.minecraft.client.input.CharacterEvent event) { return false; }
    default void moved(double x, double y) { }
    @Override default void close() { }
}

final class Surfaces {
    static final Map<String, Function<GuiScreen, GuiSurface>> FACTORIES = new ConcurrentHashMap<>();
    private Surfaces() { }
    static GuiSurface open(GuiScreen screen) {
        var factory = FACTORIES.get(screen.guiId());
        return factory == null ? null : factory.apply(screen);
    }
}
