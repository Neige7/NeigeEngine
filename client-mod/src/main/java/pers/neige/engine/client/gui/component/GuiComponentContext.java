package pers.neige.engine.client.gui.component;

import java.util.List;
import java.util.function.Supplier;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.resources.Identifier;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.evaluator.EvaluationContext;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/**
 * Services exposed by the active GUI session to individual components.
 * Components use this boundary for evaluation, layout and rendering without
 * depending on each other or owning the screen lifecycle.
 */
public interface GuiComponentContext extends ClientGuiSession {
    @NonNull EvaluationContext evaluationContext(@Nullable GuiComponent component);

    @NonNull GuiBounds bounds(@NonNull GuiComponent component);

    boolean isChecked(@NonNull String componentId);

    default long animationTicks() { return 0; }

    boolean isHovered(@NonNull GuiComponent component, int mouseX, int mouseY);

    int maximumScroll(@NonNull GuiComponent component);

    <T> @Nullable T cachedValue(@NonNull String key, @NonNull Supplier<T> supplier);

    default <T> @Nullable T cachedValue(@NonNull GuiComponent component, @NonNull String key,
                                        @NonNull Supplier<T> supplier) {
        return cachedValue(component.id() + ":" + key, supplier);
    }

    default int applyAlpha(@NonNull GuiComponent component, int color) {
        return color;
    }

    @NonNull String currentFrame(@NonNull GuiComponent component);

    @NonNull Font fontRenderer();

    @NonNull List<GuiComponent> childrenOf(@NonNull String parentId);

    void drawColor(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds, int color, int endColor);

    /** This overload expects two screen corners, then the U range followed by the V range. */
    static void blitTexture(@NonNull GuiGraphicsExtractor graphics, @NonNull Identifier texture, @NonNull GuiBounds bounds) {
        graphics.blit(texture, bounds.x(), bounds.y(), bounds.x() + Math.max(1, bounds.width()),
            bounds.y() + Math.max(1, bounds.height()), 0.0F, 1.0F, 0.0F, 1.0F);
    }

    void drawTexture(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                     @NonNull GuiBounds bounds, @NonNull String path);

    void drawMedia(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                   @NonNull GuiBounds bounds);

    void drawItem(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                  @NonNull String item, int count);

    default void drawTooltipItem(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                                 @NonNull String item, int count) {
        drawItem(graphics, bounds, item, count);
    }

    default @NonNull String slotItem(@NonNull GuiComponent component) {
        return component.item(this);
    }

    default int slotCount(@NonNull GuiComponent component) {
        return component.count(this);
    }

    void drawScrollBar(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiComponent component,
                       @NonNull GuiBounds bounds);
}
