package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.event.CancellableEvent;

/** Fires on the player's owner thread after the condition passes. Cancellation skips only this occurrence. */
@Getter
@RequiredArgsConstructor
public final class RegionTaskEvent extends CancellableEvent {
    private final @NonNull Player player;
    private final @NonNull String regionId;
    private final @NonNull String world;
    private final @NonNull String taskId;
    private final @Nullable String schedulerId;

    private static final @NonNull HandlerList HANDLERS = new HandlerList();

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
