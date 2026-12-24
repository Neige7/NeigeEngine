package pers.neige.engine.client.gui;

import static pers.neige.engine.client.gui.InventoryButtons.inventoryButton;
import static pers.neige.engine.client.gui.InventoryButtons.raw;

import com.mojang.blaze3d.platform.InputConstants;
import java.util.LinkedHashSet;
import java.util.Set;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerInput;
import net.minecraft.world.item.ItemStack;

/**
 * A physical inventory pane on an NE screen. Forward input to the player's
 * real open menu; never manufacture, edit or transmit an ItemStack here.
 * The inventory is usable only while the original player and menu own the screen.
 */
public final class PlayerInventoryInput {
    private final GuiScreen screen;
    private final LocalPlayer owner;
    private final Set<Integer> drag = new LinkedHashSet<>();
    private int button = -1;
    private boolean used;
    public PlayerInventoryInput(GuiScreen screen) {
        this.screen = screen;
        owner = Minecraft.getInstance().player;
    }
    public boolean active() {
        var mc = Minecraft.getInstance();
        return owner != null && owner == mc.player && owner.isAlive() && !owner.isRemoved()
            && !owner.isSpectator() && !owner.isCreative() && mc.gui.screen() == screen
            && mc.getConnection() != null && mc.gameMode != null && owner.inventoryMenu == owner.containerMenu;
    }
    public ItemStack carried() {
        return active() ? owner.inventoryMenu.getCarried() : ItemStack.EMPTY;
    }
    public ItemStack stack(int index) {
        return active() && raw(index) >= 0 ? owner.getInventory().getItem(index) : ItemStack.EMPTY;
    }
    private void input(int index, int arg, ContainerInput kind) {
        if (!active()) return;
        int slot = raw(index);
        if (slot < 0 && !(kind == ContainerInput.QUICK_CRAFT && index == -999)) return;
        if (slot >= 0) {
            var live = owner.inventoryMenu.getSlot(slot);
            if (live.container != owner.getInventory() || live.getContainerSlot() != index) return;
        }
        used = true;
        Minecraft.getInstance().gameMode.handleContainerInput(owner.inventoryMenu.containerId,
            slot < 0 ? -999 : slot, arg, kind, owner);
    }
    public boolean pressed(int index, int nativeButton, boolean twice, boolean shift) {
        int mouse = inventoryButton(nativeButton);
        cancel();
        if (!active() || raw(index) < 0 || mouse < 0 || mouse > 1) return false;
        if (shift) input(index, mouse, ContainerInput.QUICK_MOVE);
        else if (twice && mouse == 0 && !carried().isEmpty()) input(index, mouse, ContainerInput.PICKUP_ALL);
        else if (carried().isEmpty()) input(index, mouse, ContainerInput.PICKUP);
        else {
            button = mouse;
            drag.add(index);
        }
        return true;
    }
    public boolean dragged(int index) {
        if (button == -1 || raw(index) < 0 || !active()) return false;
        drag.add(index);
        return true;
    }
    public boolean released(int index, int nativeButton) {
        int mouse = inventoryButton(nativeButton);
        if (button == -1) return false;
        try {
            if (mouse != button || !active() || carried().isEmpty()) return true;
            if (drag.size() == 1) {
                if (drag.contains(index)) input(index, button, ContainerInput.PICKUP);
            } else {
                input(-999, AbstractContainerMenu.getQuickcraftMask(0, button), ContainerInput.QUICK_CRAFT);
                for (int slot : drag) input(slot, AbstractContainerMenu.getQuickcraftMask(1, button), ContainerInput.QUICK_CRAFT);
                input(-999, AbstractContainerMenu.getQuickcraftMask(2, button), ContainerInput.QUICK_CRAFT);
            }
            return true;
        } finally {
            cancel();
        }
    }
    public void cancel() { drag.clear(); button = -1; }
    public boolean swap(int index, int hotbar) {
        if (!active() || raw(index) < 0 || hotbar < 0 || hotbar > 8 || !carried().isEmpty()) return false;
        cancel();
        input(index, hotbar, ContainerInput.SWAP);
        return true;
    }
    public void close() {
        cancel();
        var mc = Minecraft.getInstance();
        if (used && owner != null && owner == mc.player && owner.inventoryMenu == owner.containerMenu
            && owner.isAlive() && !owner.isRemoved() && mc.getConnection() != null && !owner.inventoryMenu.getCarried().isEmpty()) {
            // A replacement screen may already be opening. LocalPlayer.closeContainer()
            // would close it as well. Only close inventory 0 and clear its predicted cursor.
            mc.getConnection().send(new net.minecraft.network.protocol.game.ServerboundContainerClosePacket(owner.inventoryMenu.containerId));
            owner.inventoryMenu.setCarried(ItemStack.EMPTY);
        }
        used = false;
    }
}

final class InventoryButtons {
    private InventoryButtons() {}
    static int raw(int index) {
        if (index < 0 || index >= 36) return -1;
        return index < 9 ? index + 36 : index;
    }
    /** Native mouse constants are not the indices used in inventory packets. */
    static int inventoryButton(int nativeButton) {
        if (nativeButton == InputConstants.MOUSE_BUTTON_LEFT) return 0;
        if (nativeButton == InputConstants.MOUSE_BUTTON_RIGHT) return 1;
        return -1;
    }
}
