package pers.neige.engine.client.platform;

import lombok.NonNull;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;

public final class Multiline extends MultiLineEditBox {
    public Multiline(@NonNull Font font, int width, int height, @NonNull Component label) {
        super(font, 0, 0, width, height, Component.empty(), label);
    }

    @Override public double scrollAmount() { return super.scrollAmount(); }
    @Override public void setScrollAmount(double value) { super.setScrollAmount(value); }
    public int maxScrollAmount() { return getMaxScrollAmount(); }
    public void refreshScrollAmount() { setScrollAmount(scrollAmount()); }
}
