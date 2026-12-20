package pers.neige.engine.event;

import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import org.bukkit.entity.Player;
import org.bukkit.event.Cancellable;
import org.bukkit.event.HandlerList;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;

/** Cancel to reject the whole gesture and its server action, including all drag targets. */
public final class SlotClickEvent extends SlotInteractionEvent implements Cancellable {
    @Getter @Setter private boolean cancelled;

    public SlotClickEvent(@NonNull Player player, @NonNull String guiId, @NonNull String sessionId,
                          @NonNull ClickType click, boolean drag, int hotbarButton, @NonNull ItemStack cursor,
                          @NonNull List<SlotSnapshot> targets) {
        super(player, guiId, sessionId, click, drag, hotbarButton, cursor, targets);
    }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
