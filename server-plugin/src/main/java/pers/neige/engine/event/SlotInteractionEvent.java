package pers.neige.engine.event;

import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import org.bukkit.entity.Player;
import org.bukkit.event.inventory.ClickType;
import org.bukkit.inventory.ItemStack;
import pers.neige.neigeitems.event.BasicEvent;

/** Describes the verified input and the pre-click state of every mapped component. */
@Getter
public abstract class SlotInteractionEvent extends BasicEvent {
    private final @NonNull Player player;
    private final @NonNull String guiId;
    private final @NonNull String sessionId;
    private final @NonNull ClickType click;
    private final boolean drag;
    private final int hotbarButton;
    private final @NonNull ItemStack cursor;
    private final @NonNull List<SlotSnapshot> targets;

    SlotInteractionEvent(@NonNull Player player, @NonNull String guiId, @NonNull String sessionId,
                         @NonNull ClickType click, boolean drag, int hotbarButton, @NonNull ItemStack cursor,
                         @NonNull List<SlotSnapshot> targets) {
        this.player = player;
        this.guiId = guiId;
        this.sessionId = sessionId;
        this.click = click;
        this.drag = drag;
        this.hotbarButton = hotbarButton;
        this.cursor = cursor.clone();
        this.targets = List.copyOf(targets);
    }

    SlotInteractionEvent(@NonNull SlotInteractionEvent source) {
        this(source.player, source.guiId, source.sessionId, source.click, source.drag, source.hotbarButton,
            source.cursor, source.targets);
    }

    public @NonNull ItemStack getCursor() { return cursor.clone(); }

    public @NonNull SlotSnapshot getTarget() { return targets.get(0); }

    public @NonNull String getComponentId() { return getTarget().getComponentId(); }

    public @NonNull String getIdentifier() { return getTarget().getIdentifier(); }
}
