package pers.neige.engine.api;

import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.entity.Entity;
import org.bukkit.entity.Player;
import org.bukkit.inventory.ItemStack;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.manager.GuiManager;
import pers.neige.engine.storage.EngineSlot;
import pers.neige.engine.storage.SlotContainer;
import pers.neige.engine.storage.SlotUserManager;

/**
 * Bound to one login. Except for setSessionVariable, call from the player's owning thread.
 * Presentation booleans indicate acceptance for dispatch, never proof that a frame was drawn.
 */
@RequiredArgsConstructor(access = AccessLevel.PACKAGE)
public final class EnginePlayer {
    public enum CostumeSlot { HEAD, CHEST, LEGS, FEET }

    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull Player player;

    private void check() {
        if (!plugin.isEnabled() || !Bukkit.isOwnedByCurrentRegion(player) || !player.isOnline()
            || Bukkit.getPlayer(player.getUniqueId()) != player) {
            throw new IllegalStateException("Expected active player on the owning thread");
        }
    }

    private @NonNull GuiManager gui() {
        check();
        return plugin.guiManager();
    }

    private @NonNull EffectManager effects() {
        check();
        return plugin.getEffects();
    }

    public @Nullable ClientLink link() { return effects().link(player); }

    public @Nullable String region() {
        check();
        return plugin.getRegions().current(player);
    }

    public @Nullable String currentScreen() { return gui().currentScreen(player); }
    public @NonNull Set<String> overlayIds() { return gui().overlayIds(player); }
    public void open(@NonNull String guiId) { gui().open(player, guiId); }
    public void close() { gui().close(player, "api"); }

    public @Nullable String session(@NonNull String id) {
        val view = gui().findInstance(player, id);
        return view == null ? null : view.sessionId;
    }

    public void showHud(@NonNull String definition, @NonNull String id, long ticks) {
        gui().openOverlay(player, definition, "hud", id, -1, 0, 0, 0, 0, 0, 0, ticks);
    }

    public void showWorldGui(@NonNull String definition, @NonNull String id, @NonNull Location at, long ticks) {
        requireWorld(at);
        gui().openOverlay(player, definition, "world", id, -1, at.getX(), at.getY(), at.getZ(), 0, 0, 0, ticks);
    }

    public void showWorldGui(@NonNull String definition, @NonNull String id, @NonNull Entity target,
                             double height, long ticks) {
        check();
        if (!Bukkit.isOwnedByCurrentRegion(target) || !target.isValid() || target.getWorld() != player.getWorld()
            || !Double.isFinite(height)) throw new IllegalArgumentException("Expected a local entity and finite height");
        gui().openOverlay(player, definition, "world", id, target.getEntityId(), 0, 0, 0, 0, height, 0, ticks);
    }

    public void hideOverlay(@NonNull String id) { gui().closeOverlay(player, id, "api"); }

    public void setVariable(@NonNull String key, @NonNull String value) { gui().setVariable(player, key, value); }

    public void setOverlayVariable(@NonNull String id, @NonNull String key, @NonNull String value) {
        gui().setOverlayVariable(player, id, key, value);
    }

    /** Safe for async callbacks. A replaced or closed session returns false. */
    public @NonNull CompletableFuture<Boolean> setSessionVariable(@NonNull String id, @NonNull String session,
                                                                 @NonNull String key, @NonNull String value) {
        return plugin.guiManager().setSessionVariable(player, id, session, key, value);
    }

    public boolean slotsReady() {
        check();
        val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
        return user != null && user.getPlayer() == player;
    }

    private @NonNull SlotContainer lock(@NonNull String container, int slot) {
        check();
        if (slot < 0) throw new IllegalArgumentException("Negative slot");
        val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
        if (user == null || user.getPlayer() != player) throw new IllegalStateException("Slots not loaded");
        val storage = user.getSlotContainer(container);
        if (!storage.tryLock()) throw new IllegalStateException("Slots busy");
        return storage;
    }

    /** Returns a detached stack with a separate amount, or null only for an empty slot. */
    public @Nullable EngineSlot getSlot(@NonNull String container, int slot) {
        val storage = lock(container, slot);
        try {
            return storage.getSlot(slot);
        } finally {
            storage.unlock();
        }
    }

    /** Preserves item components. False if a listener vetoed or superseded the change. */
    public boolean setSlot(@NonNull Plugin operator, @NonNull String container, int slot,
                           @Nullable ItemStack item, int amount) {
        val storage = lock(container, slot);
        try {
            if (!storage.setSlot(operator, slot, item, amount)) return false;
        } finally {
            storage.unlock();
        }
        plugin.guiManager().refreshSlot(player, container, slot);
        return true;
    }

    public boolean clearSlot(@NonNull Plugin operator, @NonNull String container, int slot) {
        return setSlot(operator, container, slot, null, 0);
    }

    public boolean play(@NonNull String preset) { return effects().play(player, word(preset)); }

    public boolean playAt(@NonNull String preset, @NonNull Location at) {
        requireWorld(at);
        return effects().playAt(player, word(preset), at.getX(), at.getY(), at.getZ());
    }

    public boolean attach(@NonNull String preset, @NonNull UUID entity) {
        return effects().attach(player, word(preset), entity);
    }

    public boolean stop(@NonNull String preset) { return effects().stop(player, word(preset)); }
    public boolean stopAll() { return effects().stop(player, "*"); }

    public boolean animate(@NonNull String preset, @NonNull String clip) {
        return effects().animate(player, word(preset), word(clip));
    }

    public boolean focus(@NonNull String preset, @NonNull Location at) {
        return effects().camera(player, "focus " + word(preset) + " " + coordinates(at));
    }

    public boolean focus(@NonNull String preset, @NonNull UUID entity) {
        return effects().camera(player, "focus " + word(preset) + " " + entity);
    }

    public boolean stopCamera() { return effects().camera(player, "stop"); }

    public boolean setModel(@NonNull UUID entity, @NonNull String preset) {
        return effects().model(player, entity, "set " + word(preset));
    }

    public boolean restoreModel(@NonNull UUID entity) { return effects().model(player, entity, "restore"); }

    public boolean animateEntity(@NonNull UUID entity, @NonNull String clip) {
        return effects().model(player, entity, "animate " + word(clip));
    }

    /** Dispatch a registered wheel action. Unknown actions never replace the base animation. */
    public boolean playModelEmote(@NonNull UUID entity, @NonNull String clip) {
        return effects().model(player, entity, "emote " + word(clip));
    }

    public boolean stopModelEmote(@NonNull UUID entity) {
        return effects().model(player, entity, "emote");
    }

    /**
     * Send a remote player's visual flight state after applying their model and when either flag changes.
     * Capture both flags on the target's owning thread, then dispatch on the viewer's owning thread.
     * No ability or gameplay state is changed. False means the command was not dispatched.
     */
    public boolean setModelFlight(@NonNull UUID entity, boolean flying, boolean canFly) {
        return !entity.equals(player.getUniqueId()) && effects().model(player, entity,
            "flight " + (flying ? "1" : "0") + " " + (canFly ? "1" : "0"));
    }

    public boolean setBoneVisible(@NonNull UUID entity, @NonNull String bone, boolean visible) {
        return effects().model(player, entity, (visible ? "show " : "hide ") + word(bone));
    }

    public boolean setLayer(@NonNull UUID entity, @NonNull String bone, @NonNull String clip,
                            int blendTicks, float speed, int durationTicks) {
        return effects().model(player, entity, "layer-set " + word(bone) + " " + word(clip)
            + " " + blendTicks + " " + speed + " " + durationTicks);
    }

    public boolean clearLayer(@NonNull UUID entity, @NonNull String bone) {
        return effects().model(player, entity, "layer-clear " + word(bone));
    }

    /** Pass null to restore the original equipment. */
    public boolean costume(@NonNull UUID entity, @NonNull CostumeSlot slot, @Nullable String model) {
        return effects().costume(player, entity, slot.name().toLowerCase(Locale.ROOT)
            + " " + (model == null ? "restore" : word(model)));
    }

    public boolean navigate(@NonNull Location at, double radius, @Nullable String style) {
        return route(coordinates(at) + " " + radius, style);
    }

    public boolean follow(@NonNull UUID entity, double radius, @Nullable String style) {
        return route("entity " + entity + " " + radius, style);
    }

    private boolean route(@NonNull String command, @Nullable String style) {
        return style == null ? effects().navigate(player, command) : effects().navigate(player, command, style);
    }

    public boolean stopNavigation() { return effects().navigate(player, "stop"); }

    /** Per-viewer appearance only. Never loads or modifies the physical block. */
    public boolean setBlockModel(@NonNull Location at, @NonNull String preset, boolean replace) {
        return effects().block(player, word(preset) + " " + blockPosition(at) + (replace ? " replace" : ""));
    }

    public boolean restoreBlock(@NonNull Location at) { return effects().block(player, "restore " + blockPosition(at)); }

    public boolean animateBlock(@NonNull Location at, @Nullable String clip) {
        requireWorld(at);
        return effects().blockAnimation(player, at.getBlockX(), at.getBlockY(), at.getBlockZ(), clip);
    }

    public boolean emit(@NonNull String name, @NonNull String value) {
        return effects().event(player, "emit " + word(name) + " " + value);
    }

    public boolean subscribe(@NonNull String name) { return effects().event(player, "subscribe " + word(name)); }
    public boolean unsubscribe(@NonNull String name) { return effects().event(player, "unsubscribe " + word(name)); }
    public boolean cancelEvent(@NonNull String name) { return effects().event(player, "cancel " + word(name)); }

    private @NonNull String blockPosition(@NonNull Location at) {
        requireWorld(at);
        return at.getBlockX() + " " + at.getBlockY() + " " + at.getBlockZ();
    }

    private @NonNull String coordinates(@NonNull Location at) {
        requireWorld(at);
        return at.getX() + " " + at.getY() + " " + at.getZ();
    }

    private void requireWorld(@NonNull Location at) {
        check();
        if (at.getWorld() != player.getWorld() || !Double.isFinite(at.getX())
            || !Double.isFinite(at.getY()) || !Double.isFinite(at.getZ())) {
            throw new IllegalArgumentException("Expected finite coordinates in the viewer's world");
        }
    }

    private static @NonNull String word(@NonNull String value) {
        if (value.isEmpty() || value.chars().anyMatch(c -> Character.isWhitespace(c) || Character.isISOControl(c))) {
            throw new IllegalArgumentException("Expected an ID without whitespace or control characters");
        }
        return value;
    }
}
