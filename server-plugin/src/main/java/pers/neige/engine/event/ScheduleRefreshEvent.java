package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.event.Event;
import org.bukkit.event.HandlerList;

/** Fired on the global region after advancing a configured clock. */
@Getter
@RequiredArgsConstructor
public final class ScheduleRefreshEvent extends Event {
    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull String id;
    private final long lastRefreshTime;
    private final long nextRefreshTime;
    private final long executionCount;

    @Override
    public @NonNull HandlerList getHandlers() {
        return HANDLERS;
    }

    public static @NonNull HandlerList getHandlerList() {
        return HANDLERS;
    }
}
