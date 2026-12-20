package pers.neige.engine.event;

import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.ItemStack;

/** After an accepted gesture, before running the component's server action. */
@Getter
public final class SlotClickedEvent extends SlotInteractionEvent {
    private final boolean changed;
    private final @NonNull ItemStack resultCursor;
    private final @NonNull List<SlotSnapshot> results;

    public SlotClickedEvent(@NonNull SlotClickEvent click, boolean changed, @NonNull ItemStack cursor,
                            @NonNull List<SlotSnapshot> results) {
        super(click);
        this.changed = changed;
        this.resultCursor = cursor.clone();
        this.results = List.copyOf(results);
    }

    public @NonNull ItemStack getResultCursor() { return resultCursor.clone(); }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
