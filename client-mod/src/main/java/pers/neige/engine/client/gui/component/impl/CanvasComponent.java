package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import lombok.NonNull;

public final class CanvasComponent extends GuiComponent {
    public CanvasComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        if (!path(context).isBlank() || color(context) != 0xFFFFFF) {
            context.drawTexture(graphics, this, bounds, path(context));
        }
    }
}
