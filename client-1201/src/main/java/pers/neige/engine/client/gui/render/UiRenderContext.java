package pers.neige.engine.client.gui.render;

import java.util.Map;
import lombok.NonNull;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.UiSlotStyle;
import pers.neige.engine.client.gui.motion.UiMotionEngine;

/**
 * Clean optional capability bridge exposed by client GUI and HUD sessions
 * for frame-clock motion, declarative texture clipping, text scaling, and slot styles.
 */
public interface UiRenderContext {
    @Nullable UiMotionEngine motionEngine();

    @Nullable UiSlotStyle slotStyle();

    @Nullable Map<String, Object> sectionMap(@NonNull String key);

    default @Nullable ItemStack resolveSlotItem(@NonNull GuiComponent component) {
        return null;
    }

    default @Nullable ItemStack resolveHeldSlotItem() {
        return null;
    }
}
