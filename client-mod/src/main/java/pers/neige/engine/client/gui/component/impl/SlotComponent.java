package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import lombok.NonNull;

public final class SlotComponent extends GuiComponent {
    public SlotComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        graphics.fill(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height(),
            0xFF202020);
        graphics.outline(bounds.x(), bounds.y(), bounds.width(), bounds.height(), 0xFFB0B0B0);
        context.drawItem(graphics, bounds, context.slotItem(this), context.slotCount(this));
    }

    @Override
    public boolean isInteractive() {
        return true;
    }
}
