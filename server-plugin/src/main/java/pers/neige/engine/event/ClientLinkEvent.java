package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import pers.neige.engine.effect.ClientLink;
import pers.neige.neigeitems.event.BasicEvent;

/** Non-cancellable transition on the player's owning thread. READY follows the initial effect-data send. */
@Getter
@RequiredArgsConstructor
public final class ClientLinkEvent extends BasicEvent {
    public enum Stage { READY, REJECTED, TIMEOUT, RELOAD }

    private static final @NonNull HandlerList HANDLERS = new HandlerList();
    private final @NonNull Player player;
    private final @NonNull Stage stage;
    private final @NonNull ClientLink link;

    public static @NonNull HandlerList getHandlerList() { return HANDLERS; }

    @Override
    public @NonNull HandlerList getHandlers() { return HANDLERS; }
}
