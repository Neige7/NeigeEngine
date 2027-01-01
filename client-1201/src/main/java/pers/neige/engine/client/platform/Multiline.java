package pers.neige.engine.client.platform;

import lombok.NonNull;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;

public final class Multiline extends MultiLineEditBox {
    private final boolean bordered;
    private final @Nullable Integer textColor;

    public Multiline(@NonNull Font font, int width, int height, @NonNull Component label) {
        this(font, width, height, label, true, null);
    }

    Multiline(@NonNull Font font, int width, int height, @NonNull Component label,
              boolean bordered, @Nullable Integer textColor) {
        super(font, 0, 0, width, height, Component.empty(), label);
        this.bordered = bordered;
        this.textColor = textColor;
    }

    @Override protected void renderBackground(@NonNull GuiGraphics graphics) {
        if (bordered) super.renderBackground(graphics);
    }

    public int colorOr(int fallback) { return textColor == null ? fallback : textColor; }

    @Override public double scrollAmount() { return super.scrollAmount(); }
    @Override public void setScrollAmount(double value) { super.setScrollAmount(value); }
    public int maxScrollAmount() { return getMaxScrollAmount(); }
    public void refreshScrollAmount() { setScrollAmount(scrollAmount()); }
}
