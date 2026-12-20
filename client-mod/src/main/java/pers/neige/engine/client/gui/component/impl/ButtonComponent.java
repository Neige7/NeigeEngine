package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import lombok.NonNull;

public final class ButtonComponent extends GuiComponent {
    public ButtonComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        boolean hover = context.isHovered(this, mouseX, mouseY);
        if (!paint(context, graphics, bounds, hover, false)) {
            int color = context.applyAlpha(this, hover ? hoverColor(context) : color(context));
            graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(), color);
            graphics.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 0xFFB0B0B0);
        }
        int tint = context.applyAlpha(this, 0xFFFFFFFF);
        if (!drawText(context, graphics, bounds, text(context), tint)) {
            graphics.centeredText(context.fontRenderer(), text(context), bounds.x() + bounds.width() / 2,
                bounds.y() + 7, tint);
        }
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
