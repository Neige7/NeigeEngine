package pers.neige.engine.client.gui;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;

/** Native button codes differ between SDL and GLFW. Never treat an unknown button as right. */
final class GuiControls {
    private GuiControls() {}

    static @Nullable String action(int button) {
        return switch (button) {
            case InputConstants.MOUSE_BUTTON_LEFT -> "click";
            case InputConstants.MOUSE_BUTTON_RIGHT -> "right";
            case InputConstants.MOUSE_BUTTON_MIDDLE -> "middle";
            default -> null;
        };
    }

    static boolean acceptsMiddle(@NonNull String type, boolean declared) {
        return declared && switch (type) {
            case "slot", "checkbox", "scroll", "input", "textbox", "textarea" -> false;
            default -> true;
        };
    }

    static void runPress(@NonNull ActionManager manager, @NonNull ClientGuiSession session,
                         @NonNull String id, @NonNull Map<String, List<Action>> actions,
                         @NonNull String action, boolean shift) {
        var selected = actions.get(action);
        if (selected != null) manager.execute(selected, ActionContext.press(session, id, action, shift));
    }

    static boolean closes(@NonNull String binding, @NonNull String pressed, boolean focused, boolean dragging) {
        return !focused && !dragging && binding.startsWith("key.keyboard.")
            && !binding.equals("key.keyboard.unknown") && binding.equals(pressed);
    }
}
