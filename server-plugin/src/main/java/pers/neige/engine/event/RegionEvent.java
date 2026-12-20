package pers.neige.engine.event;

import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import pers.neige.neigeitems.event.BasicEvent;

/** A committed membership transition on the player's owner thread. World is the region's world. */
@Getter
@RequiredArgsConstructor
public abstract class RegionEvent extends BasicEvent {
    public enum Cause { JOIN, MOVE, WORLD_CHANGE, RELOAD, QUIT }

    private final @NonNull Player player;
    private final @NonNull String regionId;
    private final @NonNull String world;
    private final @NonNull Cause cause;
}
