package pers.neige.engine.client.platform;

import lombok.NonNull;
import net.minecraft.client.gui.screens.Screen;
import net.minecraftforge.client.event.ScreenEvent;

public record MouseButtonEvent(double x, double y, int button) {
    public static @NonNull MouseButtonEvent from(ScreenEvent.@NonNull MouseButtonPressed event) {
        return new MouseButtonEvent(event.getMouseX(), event.getMouseY(), event.getButton());
    }
    public static @NonNull MouseButtonEvent from(ScreenEvent.@NonNull MouseButtonReleased event) {
        return new MouseButtonEvent(event.getMouseX(), event.getMouseY(), event.getButton());
    }
    public static @NonNull MouseButtonEvent from(ScreenEvent.@NonNull MouseDragged event) {
        return new MouseButtonEvent(event.getMouseX(), event.getMouseY(), event.getMouseButton());
    }
    public boolean hasShiftDown() { return Screen.hasShiftDown(); }
    public void press(@NonNull Screen screen) { screen.mouseClicked(x, y, button); }
    public void drag(@NonNull Screen screen, double dx, double dy) { screen.mouseDragged(x, y, button, dx, dy); }
    public void release(@NonNull Screen screen) { screen.mouseReleased(x, y, button); }
}
