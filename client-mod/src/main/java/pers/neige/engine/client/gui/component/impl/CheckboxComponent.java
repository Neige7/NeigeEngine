package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import lombok.NonNull;
import lombok.val;

public final class CheckboxComponent extends GuiComponent {
    public CheckboxComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime,
                             @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        boolean checked = context.isChecked(id());
        boolean hover = context.isHovered(this, mouseX, mouseY);
        int boxSize = Math.min(Math.max(12, bounds.height()), Math.max(12, bounds.width()));
        if (!paint(context, graphics, new GuiBounds(bounds.x(), bounds.y(), boxSize, boxSize), hover, checked)) {
            int color = context.applyAlpha(this, hover ? hoverColor(context) : checked ? checkedColor(context) : uncheckedColor(context));
            graphics.fill(bounds.x(), bounds.y(), bounds.x() + boxSize, bounds.y() + boxSize, color);
            graphics.outline(bounds.x(), bounds.y(), boxSize, boxSize, 0xFFB0B0B0);
        }
        if (checked) graphics.centeredText(context.fontRenderer(), "✓", bounds.x() + boxSize / 2,
            bounds.y() + 2, context.applyAlpha(this, 0xFFFFFFFF));
        val value = text(context);
        if (value.isEmpty()) return;
        val caption = new GuiBounds(bounds.x() + boxSize + 4, bounds.y() + 2,
            bounds.width() - boxSize - 4, bounds.height() - 2);
        int tint = context.applyAlpha(this, 0xFFFFFFFF);
        if (!drawText(context, graphics, caption, value, tint)) {
            graphics.text(context.fontRenderer(), value, caption.x(), caption.y(), tint);
        }
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
