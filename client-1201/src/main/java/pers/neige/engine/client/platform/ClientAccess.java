package pers.neige.engine.client.platform;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.components.EditBox;
import pers.neige.engine.common.gui.GuiInputData;
import net.minecraft.network.chat.Component;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import net.minecraftforge.client.event.RegisterGuiOverlaysEvent;
import net.minecraftforge.client.event.RenderTooltipEvent;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.interfaceview.InterfaceManager;
import pers.neige.engine.client.gui.overlay.OverlayManager;

public final class ClientAccess {
    private ClientAccess() {}

    public static @NonNull ItemStack displayItem(@NonNull ClientLevel level, java.io.@NonNull InputStream bytes)
            throws java.io.IOException {
        try (val input = new java.io.DataInputStream(new java.util.zip.GZIPInputStream(bytes))) {
            return ItemStack.of(NbtIo.read(input, new NbtAccounter(524288L)));
        }
    }

    public static void tooltip(RenderTooltipEvent.@NonNull Pre event, @NonNull GuiScreen gui) {
        // Forge fires Pre before vanilla moves the tooltip above inventory items and their counts.
        val graphics = event.getGraphics();
        val pose = graphics.pose();
        pose.pushPose();
        try {
            pose.translate(0, 0, 400);
            gui.renderTooltip(new GuiGraphicsExtractor(graphics), event.getItemStack(), event.getX(), event.getY(),
                event.getScreenWidth(), event.getScreenHeight());
        } finally {
            pose.popPose();
        }
    }

    public static void overlays(@NonNull RegisterGuiOverlaysEvent event, @NonNull OverlayManager overlays) {
        event.registerBelowAll(OverlayManager.WORLD_LAYER_ID.getPath(),
            (gui, graphics, delta, w, h) -> overlays.render(new GuiGraphicsExtractor(graphics), delta, "world"));
        event.registerAboveAll(OverlayManager.HUD_LAYER_ID.getPath(),
            (gui, graphics, delta, w, h) -> overlays.render(new GuiGraphicsExtractor(graphics), delta, "hud"));
    }

    public static void tab(@NonNull RegisterGuiOverlaysEvent event, @NonNull InterfaceManager interfaces) {
        event.registerAboveAll(InterfaceManager.TAB_LAYER_ID.getPath(),
            (gui, graphics, delta, w, h) -> interfaces.renderTab(new GuiGraphicsExtractor(graphics), delta));
    }

    public static net.minecraft.world.entity.@Nullable Entity entity(
            net.minecraft.world.level.@NonNull Level level, java.util.@NonNull UUID id) {
        return level instanceof pers.neige.engine.client.mixin.ClientLevelAccess access
            ? access.neigeengine$entities().get(id) : null;
    }

    public static void dirty(int left, int bottom, int front, int right, int top, int back) {
        Minecraft.getInstance().levelRenderer.setBlocksDirty(left << 4, bottom << 4, front << 4,
            right << 4, top << 4, back << 4);
    }

    public static net.minecraft.client.gui.components.@NonNull EditBox singleLine(
            @NonNull Font font, int width, int height, @NonNull Component label) {
        return new Editor(font, width, height, label);
    }

    public static final class Editor extends EditBox {
        private boolean editable = true;

        public Editor(@NonNull Font font, int width, int height, @NonNull Component label) {
            super(font, 0, 0, width, height, label);
            setFilter(text -> {
                for (int i = 0; i < text.length(); i++) {
                    char c = text.charAt(i);
                    if (Character.isHighSurrogate(c)) {
                        if (++i == text.length() || !Character.isLowSurrogate(text.charAt(i))) return false;
                    } else if (Character.isLowSurrogate(c)) return false;
                }
                return true;
            });
        }

        @Override public void setEditable(boolean value) {
            super.setEditable(value);
            editable = value;
        }

        public boolean composing() { return false; }
        public boolean editable() { return editable; }
        public void borderless() { setBordered(false); }
    }

    // The 1.20.1 multiline widget has no style builder.
    public static @NonNull Multiline multiline(@NonNull Font font, int width, int height,
                                               @NonNull Component label, @NonNull GuiInputData options) {
        return multiline(font, width, height, label);
    }

    public static @NonNull Multiline multiline(@NonNull Font font, int width, int height, @NonNull Component label) {
        return new Multiline(font, width, height, label);
    }

    public static @Nullable Screen screen() { return Minecraft.getInstance().screen; }
    public static @NonNull String name(@NonNull LocalPlayer player) { return player.getGameProfile().getName(); }
    public static @NonNull String dimension(@NonNull LocalPlayer player) {
        return player.level().dimension().location().toString();
    }
    public static @NonNull String mode(@NonNull LocalPlayer player) {
        return Minecraft.getInstance().gameMode.getPlayerMode().getName();
    }
    public static int selected(@NonNull LocalPlayer player) { return player.getInventory().selected; }
}
