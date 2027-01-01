package pers.neige.engine.client.gui.interfaceview;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.platform.InputConstants;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.recipebook.RecipeBookComponent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.mixin.ContainerScreenAccess;
import pers.neige.engine.client.mixin.ProgressScreenAccess;
import static pers.neige.engine.client.gui.interfaceview.NativeLayout.*;

/** The original screen keeps ticking, owning keyboard focus, inventory prediction and network actions. */
@RequiredArgsConstructor
final class NativeSurface {
    private final @NonNull String type;
    private final @NonNull GuiScreen gui;
    private final @Nullable Screen host;
    private final @NonNull GuiBounds[] slots = new GuiBounds[39];
    private @Nullable GuiBounds grid, inputBox, respawnBox, exitBox;
    private @Nullable EditBox input;
    private @Nullable GuiBounds savedInput;
    private @Nullable Button respawn, exit;
    private boolean active, movingStack, failed;
    private int frames, fallbackFrames, clicks, blocked, waiting, selected = -1, lastSlot = -1;

    boolean active() { return active; }

    boolean draw(@NonNull GuiGraphicsExtractor graphics, int x, int y) {
        if (failed) return false;
        try {
            boolean bottom = type.equals("chat") || type.equals("hotbar");
            if (!gui.renderNative(graphics, x, y, bottom, () -> valid(graphics.guiWidth(), graphics.guiHeight()))) {
                fallbackFrames++;
                release();
                return false;
            }
            switch (type) {
                case "chat" -> moveInput();
                case "furnace" -> drawFurnace(graphics, x, y);
                case "hotbar" -> drawHotbar(graphics);
                case "death" -> {
                    if (!respawn.active) {
                        waiting++;
                        shade(graphics, respawnBox, 0x99000000);
                    }
                    if (!exit.active) shade(graphics, exitBox, 0x99000000);
                }
            }
            active = true;
            frames++;
            return true;
        } catch (RuntimeException error) {
            failed = true;
            release();
            java.util.logging.Logger.getLogger("NeigeEngine").warning("原版界面恢复默认绘制 " + type + " "
                + error.getClass().getSimpleName());
            return false;
        }
    }

    private boolean valid(int width, int height) {
        switch (type) {
            case "chat" -> {
                inputBox = gui.nativeBounds("native-chat-input");
                if (!fits(inputBox, 32, 10, width, height)) return false;
                for (val child : host.children()) {
                    if (!(child instanceof EditBox edit)) continue;
                    if (input != edit) {
                        restoreInput();
                        input = edit;
                        savedInput = new GuiBounds(edit.getX(), edit.getY(), edit.getWidth(), edit.getHeight());
                    }
                    return true;
                }
                return false;
            }
            case "death" -> {
                respawnBox = gui.nativeBounds("native-respawn");
                exitBox = gui.nativeBounds("native-quit");
                if (!fits(respawnBox, 16, 12, width, height) || !fits(exitBox, 16, 12, width, height)
                    || overlaps(respawnBox, exitBox)) return false;
                if (respawn == null || !host.children().contains(respawn) || !host.children().contains(exit)) {
                    respawn = button("deathScreen.respawn");
                    exit = button("deathScreen.titleScreen");
                }
                return respawn != null && exit != null && respawn.visible && exit.visible;
            }
            case "loading" -> {
                // ProgressScreen handles stop() in its native draw pass.
                return !(host instanceof ProgressScreenAccess progress && progress.neigeengine$stopped())
                    && fits(gui.nativeBounds("native-progress"), 1, 1, width, height);
            }
            case "hotbar" -> {
                val player = Minecraft.getInstance().player;
                if (player == null || player.isSpectator()) return false;
                val box = gui.nativeBounds("native-hotbar");
                if (!fits(box, 144, 16, width, height)) return false;
                grid(box, 1, 0);
                return true;
            }
            case "furnace" -> {
                val player = Minecraft.getInstance().player;
                if (!(host instanceof AbstractFurnaceScreen<?> furnace) || player == null
                    || furnace.getMenu() != player.containerMenu || player.containerMenu.slots.size() != slots.length) return false;
                for (val child : host.children()) {
                    if (child instanceof RecipeBookComponent<?> recipes && recipes.isVisible()) return false;
                }
                val box = gui.nativeBounds("native-inventory");
                if (!fits(box, 144, 64, width, height)) return false;
                slots[0] = gui.nativeBounds("native-input");
                slots[1] = gui.nativeBounds("native-fuel");
                slots[2] = gui.nativeBounds("native-output");
                for (int slot = 0; slot < 3; slot++) {
                    if (!fits(slots[slot], 16, 16, width, height) || overlaps(slots[slot], box)) return false;
                    for (int other = 0; other < slot; other++) if (overlaps(slots[slot], slots[other])) return false;
                }
                grid(box, 4, 3);
                return true;
            }
            default -> { return false; }
        }
    }

    private void grid(@NonNull GuiBounds box, int rows, int offset) {
        if (box.equals(grid)) return;
        grid = box;
        for (int i = 0; i < rows * 9; i++) slots[offset + i] = cell(box, i, rows);
    }

    private @Nullable Button button(@NonNull String key) {
        val message = Component.translatable(key).getString();
        for (val child : host.children()) {
            if (child instanceof Button button && button.getMessage().getString().equals(message)) return button;
        }
        return null;
    }

    private void moveInput() {
        // Do not inspect, store or replace the player's text.
        input.setX(inputBox.x());
        input.setY(inputBox.y() + (inputBox.height() - input.getHeight()) / 2);
        if (input.getWidth() != inputBox.width()) input.setWidth(inputBox.width());
    }

    private void restoreInput() {
        if (input == null) return;
        input.setX(savedInput.x());
        input.setY(savedInput.y());
        input.setWidth(savedInput.width());
        input = null;
        savedInput = null;
    }

    void release() {
        restoreInput();
        if (active && host instanceof ContainerScreenAccess container) container.neigeengine$hover(null);
        movingStack = false;
        active = false;
    }

    private void drawHotbar(@NonNull GuiGraphicsExtractor graphics) {
        val player = Minecraft.getInstance().player;
        val inventory = player.getInventory();
        selected = inventory.getSelectedSlot();
        for (int slot = 0; slot < 9; slot++) {
            outline(graphics, slots[slot], slot == selected ? 0xFFF8D77A : 0x553B6886);
            if (slot == selected) shade(graphics, slots[slot], 0x99F2C557);
            item(graphics, slots[slot], inventory.getItem(slot));
        }
        val offhand = gui.nativeBounds("native-offhand");
        if (fits(offhand, 16, 16, graphics.guiWidth(), graphics.guiHeight())) item(graphics, offhand, player.getOffhandItem());
    }

    private void drawFurnace(@NonNull GuiGraphicsExtractor graphics, int x, int y) {
        val menu = ((AbstractFurnaceScreen<?>) host).getMenu();
        int hovered = slotAt(x, y);
        ((ContainerScreenAccess) host).neigeengine$hover(hovered < 0 ? null : menu.getSlot(hovered));
        for (int i = 0; i < slots.length; i++) {
            outline(graphics, slots[i], 0x66557D93);
            if (i == hovered) shade(graphics, slots[i], 0x66FFFFFF);
            item(graphics, slots[i], menu.getSlot(i).getItem());
        }
        if (!menu.getCarried().isEmpty()) item(graphics, new GuiBounds(x - 8, y - 8, 16, 16), menu.getCarried());
        else if (hovered >= 0 && menu.getSlot(hovered).hasItem()) {
            graphics.setTooltipForNextFrame(Minecraft.getInstance().font, menu.getSlot(hovered).getItem(), x, y);
        }
    }

    private static void shade(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds box, int color) {
        graphics.fill(box.x(), box.y(), box.x() + box.width(), box.y() + box.height(), color);
    }

    private static void outline(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds box, int color) {
        graphics.outline(box.x(), box.y(), box.width(), box.height(), color);
    }

    private static void item(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds box, @NonNull ItemStack stack) {
        if (stack.isEmpty()) return;
        int x = box.x() + (box.width() - 16) / 2, y = box.y() + (box.height() - 16) / 2;
        graphics.item(stack, x, y);
        graphics.itemDecorations(Minecraft.getInstance().font, stack, x, y);
    }

    private int slotAt(double x, double y) {
        for (int i = 0; i < slots.length; i++) if (hit(slots[i], x, y)) return i;
        return -1;
    }

    private @NonNull MouseButtonEvent map(@NonNull MouseButtonEvent event, int index) {
        val screen = (AbstractFurnaceScreen<?>) host;
        val slot = screen.getMenu().getSlot(index);
        return new MouseButtonEvent(screen.getLeftPos() + slot.x + 8, screen.getTopPos() + slot.y + 8, event.buttonInfo());
    }

    boolean press(@NonNull MouseButtonEvent event, boolean twice) {
        double x = event.x(), y = event.y();
        if (type.equals("chat") && hit(inputBox, x, y)) return false;
        if (type.equals("death")) {
            val button = hit(respawnBox, x, y) ? respawn : hit(exitBox, x, y) ? exit : null;
            if (button != null) {
                if (event.button() == InputConstants.MOUSE_BUTTON_LEFT && button.active && button.visible) button.onPress(event);
                else blocked++;
                return true;
            }
        }
        if (type.equals("furnace")) {
            int index = slotAt(x, y);
            if (index >= 0) {
                lastSlot = index;
                movingStack = true;
                host.mouseClicked(map(event, index), twice);
                clicks++;
                return true;
            }
        }
        if (!movingStack && gui.clickNative(x, y, event.button(), event.hasShiftDown())) {
            clicks++;
            return true;
        }
        return !type.equals("chat");
    }

    boolean drag(@NonNull MouseButtonEvent event, double dx, double dy) {
        if (movingStack) {
            int index = slotAt(event.x(), event.y());
            if (index >= 0) host.mouseDragged(map(event, index), dx, dy);
        }
        return !type.equals("chat");
    }

    boolean up(@NonNull MouseButtonEvent event) {
        if (movingStack) {
            movingStack = false;
            int index = slotAt(event.x(), event.y());
            host.mouseReleased(map(event, index < 0 ? lastSlot : index));
        }
        return !type.equals("chat");
    }

    @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("active", active);
        state.addProperty("frames", frames);
        state.addProperty("fallback-frames", fallbackFrames);
        state.addProperty("clicks", clicks);
        state.addProperty("slot", lastSlot);
        state.addProperty("blocked", blocked);
        state.addProperty("waiting-frames", waiting);
        state.addProperty("respawn-ready", respawn != null && respawn.active);
        state.addProperty("selected-slot", selected);
        state.addProperty("input-focused", input != null && input.isFocused() && host.getFocused() == input);
        state.addProperty("input-x", input == null ? -1 : input.getX());
        state.addProperty("failed", failed);
        return state;
    }
}
