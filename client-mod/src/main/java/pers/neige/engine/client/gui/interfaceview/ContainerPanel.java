package pers.neige.engine.client.gui.interfaceview;

import com.mojang.blaze3d.platform.InputConstants;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.gui.ContainerSurface;
import pers.neige.engine.client.mixin.ContainerScreenAccess;

/** Remaps pointer events while preserving the vanilla container and all of its transaction logic. */
final class ContainerPanel {
    private final AbstractContainerScreen<?> host;
    private final ContainerSurface layer;
    private boolean drawn, failed;
    private int held = -1;
    private boolean action;

    static @Nullable ContainerPanel open(AbstractContainerScreen<?> host) {
        try {
            var layer = ContainerSurface.open(host);
            return layer == null ? null : new ContainerPanel(host, layer);
        } catch (RuntimeException ex) {
            java.util.logging.Logger.getLogger("NeigeEngine").warning("Container layout rejected: " + ex);
            return null;
        }
    }
    private ContainerPanel(AbstractContainerScreen<?> host, ContainerSurface layer) {
        this.host = host;
        this.layer = layer;
    }
    private boolean ownsMenu() {
        var mc = Minecraft.getInstance();
        return !failed && mc.player != null && mc.player.containerMenu == host.getMenu()
            && mc.gui.screen() == host;
    }
    private boolean valid(int slot) {
        return slot >= 0 && slot < host.getMenu().slots.size() && host.getMenu().getSlot(slot).isActive();
    }
    private void hover(int slot) {
        ((ContainerScreenAccess) host).neigeengine$hover(valid(slot) ? host.getMenu().getSlot(slot) : null);
    }
    boolean draw(GuiGraphicsExtractor graphics, int x, int y) {
        if (!ownsMenu()) return false;
        try {
            layer.draw(graphics, x, y, 0);
            hover(layer.slotAt(x, y));
            var carried = host.getMenu().getCarried();
            if (!carried.isEmpty()) {
                graphics.item(carried, x - 8, y - 8, 0);
                graphics.itemDecorations(Minecraft.getInstance().font, carried, x - 8, y - 8);
            }
            drawn = true;
            return true;
        } catch (RuntimeException error) {
            failed = true;
            hover(-1);
            java.util.logging.Logger.getLogger("NeigeEngine").warning("Container drawing fell back to vanilla: " + error);
            return false;
        }
    }
    private MouseButtonEvent translate(MouseButtonEvent e, int index) {
        var cell = host.getMenu().getSlot(index);
        return new MouseButtonEvent(host.getLeftPos()+cell.x+8, host.getTopPos()+cell.y+8, e.buttonInfo());
    }
    boolean press(MouseButtonEvent e, boolean twice) {
        if (!drawn || !ownsMenu()) return false;
        int index = layer.slotAt(e.x(),e.y());
        if (index < 0) {
            index = layer.actionAt(e.x(), e.y(), e.button());
            action = valid(index);
        } else action = false;
        held = -1;
        if (valid(index)) {
            if (action) {
                // An explicit button has no drag gesture or shift/double-click modifier.
                // Use the same predicted menu transaction as a plain click on the server slot.
                var client = Minecraft.getInstance();
                if (!host.getMenu().getCarried().isEmpty() || client.gameMode == null || client.player == null
                        || (e.button() != InputConstants.MOUSE_BUTTON_LEFT && e.button() != InputConstants.MOUSE_BUTTON_RIGHT)) return true;
                int transactionButton = e.button() == InputConstants.MOUSE_BUTTON_LEFT ? 0 : 1;
                client.gameMode.handleContainerInput(host.getMenu().containerId, index, transactionButton,
                        net.minecraft.world.inventory.ContainerInput.PICKUP, client.player);
                return true;
            }
            held = index;
            host.mouseClicked(translate(e, index), twice);
        } else layer.pressed(e,twice);
        return true;
    }
    boolean drag(MouseButtonEvent e, double dx, double dy) {
        if (!drawn || !ownsMenu()) return false;
        if (action) return true;
        if (held < 0) layer.dragged(e,dx,dy);
        else {
            int index = layer.slotAt(e.x(),e.y());
            if (valid(index)) host.mouseDragged(translate(e,index),dx,dy);
        }
        return true;
    }
    boolean up(MouseButtonEvent e) {
        if (!drawn || !ownsMenu()) return false;
        if (action) { action=false; return true; }
        if (held >= 0) {
            int index = layer.slotAt(e.x(),e.y());
            if (!valid(index)) index=held;
            if (valid(index)) host.mouseReleased(translate(e,index));
            held=-1;
        } else layer.released(e);
        return true;
    }
    boolean scroll(double x,double y,double dx,double dy) {
        if (!drawn || !ownsMenu()) return false;
        layer.scrolled(x,y,dx,dy);
        return true;
    }
    void close() {
        hover(-1);
        held=-1;
        drawn=false;
        try {
            layer.close();
        } catch (RuntimeException error) {
            java.util.logging.Logger.getLogger("NeigeEngine").warning("Container cleanup failed: " + error);
        }
    }
}
