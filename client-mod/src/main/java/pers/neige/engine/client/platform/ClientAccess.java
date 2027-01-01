package pers.neige.engine.client.platform;

import lombok.NonNull;
import java.util.ArrayList;
import java.util.List;
import lombok.val;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.input.PreeditEvent;
import pers.neige.engine.common.gui.GuiInputData;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.item.component.TooltipDisplay;
import net.minecraft.client.gui.Font;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.NbtOps;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.RenderTooltipEvent;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.interfaceview.InterfaceManager;
import pers.neige.engine.client.gui.overlay.OverlayManager;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.item.ItemComponentView;

public final class ClientAccess {
    private ClientAccess() {}

    public static @NonNull ItemStack displayItem(@NonNull ClientLevel level, java.io.@NonNull InputStream bytes)
            throws java.io.IOException {
        var nbt = NbtIo.readCompressed(bytes, NbtAccounter.create(524288L));
        var context = level.registryAccess().createSerializationContext(NbtOps.INSTANCE);
        return ItemStack.CODEC.parse(context, nbt).result().orElse(ItemStack.EMPTY);
    }

    public static boolean hidesPreviewTooltip(ItemStack stack) {
        return !stack.isEmpty() && stack.getOrDefault(DataComponents.TOOLTIP_DISPLAY, TooltipDisplay.DEFAULT).hideTooltip();
    }

    public static void previewTooltip(GuiGraphicsExtractor graphics, Font font, ItemStack stack,
                                      List<String> lines, int x, int y) {
        if (hidesPreviewTooltip(stack)) return;
        if (lines.isEmpty()) {
            if (!stack.isEmpty()) graphics.setTooltipForNextFrame(font, stack, x, y);
            return;
        }
        var text = new ArrayList<Component>();
        if (!stack.isEmpty()) text.addAll(Screen.getTooltipFromItem(Minecraft.getInstance(), stack));
        for (String line : lines) text.add(Component.literal(line));
        if (stack.isEmpty()) graphics.setComponentTooltipForNextFrame(font, text, x, y);
        else graphics.setTooltipForNextFrame(font, text, stack.getTooltipImage(), stack, x, y,
            stack.get(DataComponents.TOOLTIP_STYLE), true);
    }

    public static void tooltip(RenderTooltipEvent.@NonNull Pre event, @NonNull GuiScreen gui) {
        tooltip(event, gui, ClientItemCondition.view(event.getItemStack()));
    }

    public static void tooltip(RenderTooltipEvent.@NonNull Pre event, @NonNull GuiScreen gui,
                               @NonNull ItemComponentView view) {
        gui.renderTooltip(event.getGraphics(), view, event.getX(), event.getY(),
            event.getScreenWidth(), event.getScreenHeight());
    }

    public static void overlays(@NonNull RegisterGuiLayersEvent event, @NonNull OverlayManager overlays) {
        event.registerBelowAll(OverlayManager.WORLD_LAYER_ID, (graphics, delta) -> overlays.render(graphics, delta.getGameTimeDeltaPartialTick(false), "world"));
        event.registerAboveAll(OverlayManager.HUD_LAYER_ID, (graphics, delta) -> overlays.render(graphics, delta.getGameTimeDeltaPartialTick(false), "hud"));
    }

    public static void tab(@NonNull RegisterGuiLayersEvent event, @NonNull InterfaceManager interfaces) {
        event.registerAboveAll(InterfaceManager.TAB_LAYER_ID, (graphics, delta) -> interfaces.renderTab(graphics, delta.getGameTimeDeltaPartialTick(false)));
    }

    public static net.minecraft.world.entity.@Nullable Entity entity(
            net.minecraft.world.level.@NonNull Level level, java.util.@NonNull UUID id) {
        return level.getEntity(id);
    }

    public static @NonNull MultiLineEditBox multiline(@NonNull Font font, int width, int height, @NonNull Component label) {
        return MultiLineEditBox.builder().setShowDecorations(false).build(font, width, height, label);
    }

    public static @NonNull MultiLineEditBox multiline(@NonNull Font font, int width, int height,
                                                       @NonNull Component label, @NonNull GuiInputData options) {
        if (options.bordered() && options.textColor() == null) return multiline(font, width, height, label);
        val builder = MultiLineEditBox.builder().setShowDecorations(false);
        if (!options.bordered()) builder.setShowBackground(false).setTextShadow(false);
        if (options.textColor() != null) builder.setTextColor(options.textColor()).setCursorColor(options.textColor());
        return builder.build(font, width, height, label);
    }

    /** canConsumeInput() also requires focus. Track editability and composition independently. */
    public static final class Editor extends EditBox {
        private boolean editable = true;
        private boolean composing;

        public Editor(@NonNull Font font, int width, int height, @NonNull Component label) {
            super(font, width, height, label);
        }

        @Override public void setEditable(boolean value) {
            super.setEditable(value);
            editable = value;
        }

        @Override public boolean preeditUpdated(@Nullable PreeditEvent event) {
            composing = event != null;
            return super.preeditUpdated(event);
        }

        public boolean composing() { return composing; }
        public boolean editable() { return editable; }
        public void borderless() { setBordered(false); setTextShadow(false); }
    }

    public static @Nullable Screen screen() { return Minecraft.getInstance().gui.screen(); }
    public static @NonNull String name(@NonNull LocalPlayer player) { return player.getPlainTextName(); }
    public static @NonNull String dimension(@NonNull LocalPlayer player) {
        return player.level().dimension().identifier().toString();
    }
    public static @NonNull String mode(@NonNull LocalPlayer player) {
        return player.gameMode().getSerializedName();
    }
    public static int selected(@NonNull LocalPlayer player) { return player.getInventory().getSelectedSlot(); }
}
