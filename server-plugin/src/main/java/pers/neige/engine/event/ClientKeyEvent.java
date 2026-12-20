package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import pers.neige.neigeitems.event.CancellableEvent;

/** Server-validated binding, after condition and cooldown checks, before its combo and action. */
@Getter
@RequiredArgsConstructor
public final class ClientKeyEvent extends CancellableEvent {
    public enum Phase { PRESS, RELEASE, SHORT, LONG }

    private final @NonNull Player player;
    private final @NonNull String keyId;
    private final @NonNull Phase phase;

    private static final @NonNull HandlerList HANDLERS = new HandlerList();

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
