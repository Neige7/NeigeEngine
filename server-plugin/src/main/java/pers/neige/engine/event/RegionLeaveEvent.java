package pers.neige.engine.event;

import lombok.NonNull;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;

/** Fired before the configured leave action, even if that action is absent or denied. */
public final class RegionLeaveEvent extends RegionEvent {
    public RegionLeaveEvent(@NonNull Player player, @NonNull String regionId, @NonNull String world, @NonNull Cause cause) {
        super(player, regionId, world, cause);
    }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
