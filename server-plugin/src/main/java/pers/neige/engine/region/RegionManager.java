package pers.neige.engine.region;

import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Location;
import org.bukkit.World;
import org.bukkit.entity.Player;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.event.RegionEnterEvent;
import pers.neige.engine.event.RegionEvent.Cause;
import pers.neige.engine.event.RegionLeaveEvent;
import pers.neige.engine.event.RegionTaskEvent;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.engine.region.RegionIndex.Region;
import pers.neige.engine.schedule.ScheduleManager;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.neigeitems.action.Condition;

@RequiredArgsConstructor
public final class RegionManager {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    private final @NonNull Map<UUID, Watch> watches = new ConcurrentHashMap<>();
    private volatile @NonNull RegionIndex index = new RegionIndex(new ScheduleManager.Batch());

    /** Immutable snapshot in definition order. Spatial queries do not read live chunks. */
    public @NonNull List<String> ids() { return index.ids(); }

    /** Highest priority match, with definition order breaking ties. */
    public @Nullable String find(@NonNull String world, double x, double y, double z) {
        val found = index.find(world, x, y, z);
        return found == null ? null : found.id();
    }

    /** Tests one region even when another overlapping region has higher priority. */
    public boolean contains(@NonNull String id, @NonNull String world, double x, double y, double z) {
        return index.contains(id, world, x, y, z);
    }

    /** Last committed membership. Call only from the player's owning thread. */
    public @Nullable String current(@NonNull Player player) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) throw new IllegalStateException("Expected player owner thread");
        val watch = watches.get(player.getUniqueId());
        return watch == null || watch.player != player || watch.active == null ? null : watch.active.id();
    }

    public @Nullable Runnable prepareReload(@NonNull ScheduleManager.Batch clocks) {
        try {
            val source = ConfigFolder.REGIONS.load(plugin.getDataFolder().toPath());
            val next = RegionIndex.load(source, actions::compile, actions::compileGuard, clocks);
            return () -> {
                index = next;
                // Already running watches refresh on their next owner tick, including removal of all regions.
                if (next.empty()) return;
                for (val player : Bukkit.getOnlinePlayers()) {
                    player.getScheduler().run(plugin, ignored -> join(player, Cause.RELOAD), null);
                }
            };
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("区域事件加载失败，保留原配置。"
                + (error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName()));
            return null;
        }
    }

    public void join(@NonNull Player player) {
        join(player, Cause.JOIN);
    }

    private void join(@NonNull Player player, @NonNull Cause initial) {
        if (index.empty() || !player.isOnline()) return;
        val id = player.getUniqueId();
        val previous = watches.get(id);
        if (previous != null && previous.player == player) return;
        val watch = new Watch(player, initial);
        watches.put(id, watch);
        // Folia async teleports can bypass PlayerTeleportEvent. Sample the committed destination instead.
        player.getScheduler().runAtFixedRate(plugin, task -> {
            if (watches.get(id) != watch) {
                task.cancel();
                return;
            }
            watch.tick();
            val current = index;
            if (watch.previous == current && current.empty() && watches.remove(id, watch)) task.cancel();
        }, () -> watches.remove(id, watch), 1L, 1L);
    }

    public void quit(@NonNull Player player) {
        val id = player.getUniqueId();
        val watch = watches.get(id);
        if (watch != null && watch.player == player && watches.remove(id, watch)) watch.leave(Cause.QUIT);
    }

    public void clear() {
        watches.clear();
    }

    @RequiredArgsConstructor
    private final class Watch {
        private final @NonNull Player player;
        private final @NonNull Cause initial;
        private @Nullable RegionIndex previous;
        private @Nullable Region active;
        private @Nullable World world;
        private double x, y, z;
        private final @NonNull Location position = new Location(null, 0, 0, 0);
        private boolean precise;
        private long age;
        private long @NonNull [] due = new long[0];

        private boolean samePosition() {
            if (player.getWorld() != world) return false;
            player.getLocation(position);
            if (precise) return position.getX() == x && position.getY() == y && position.getZ() == z;
            return position.getBlockX() == Location.locToBlock(x)
                && position.getBlockY() == Location.locToBlock(y)
                && position.getBlockZ() == Location.locToBlock(z);
        }

        void tick() {
            val current = index;
            if (previous != current || !samePosition()) update(current);
            if (active != null && !active.tasks().isEmpty() && valid(current)) runTasks(current, active);
        }

        private boolean valid(@NonNull RegionIndex current) {
            return previous == current && index == current && watches.get(player.getUniqueId()) == this
                && player.isOnline() && samePosition();
        }

        private void update(@NonNull RegionIndex current) {
            val cause = world == null ? initial : world != player.getWorld() ? Cause.WORLD_CHANGE
                : previous != current ? Cause.RELOAD : Cause.MOVE;
            previous = current;
            val changedWorld = world != player.getWorld();
            world = player.getWorld();
            precise = current.precise(world.getName());
            player.getLocation(position);
            x = position.getX();
            y = position.getY();
            z = position.getZ();
            val next = current.find(world.getName(), x, y, z);
            if (!changedWorld && active == next) return;
            boolean continuing = !changedWorld && active != null && next != null && active.id().equals(next.id());
            if (active != null && !continuing) {
                leave(cause);
                // A leave action can teleport, disconnect or reload the plugin. Never enter a stale destination.
                if (!valid(current)) {
                    return;
                }
            }
            active = next;
            if (next == null) return;
            age = 0;
            due = new long[next.tasks().size()];
            for (int i = 0; i < due.length; i++) {
                val task = next.tasks().get(i);
                due[i] = task.scheduler() == null ? task.delay() : current.count(task.scheduler()) + 1;
            }
            if (!continuing) {
                new RegionEnterEvent(player, next.id(), next.world(), cause).call();
                if (active == next && valid(current)) fire(next, "enter", next.enter().action(), next.enter().condition(), null);
            }
        }

        private void runTasks(@NonNull RegionIndex current, @NonNull Region region) {
            for (int i = 0; i < due.length; i++) {
                val task = region.tasks().get(i);
                long now = task.scheduler() == null ? age : current.count(task.scheduler());
                if (now < due[i]) continue;
                // Denial consumes this occurrence, including a one-shot. Never replay on restoration.
                due[i] = task.nextDue(now);
                fire(region, "task", task.action(), task.condition(), task);
                if (active != region || !valid(current)) return;
            }
            age++;
        }

        void leave(@NonNull Cause cause) {
            val old = active;
            active = null;
            if (old == null) return;
            new RegionLeaveEvent(player, old.id(), old.world(), cause).call();
            if (cause == Cause.QUIT || previous != null && valid(previous)) {
                fire(old, "leave", old.leave().action(), old.leave().condition(), null);
            }
        }

        private void fire(@NonNull Region region, @NonNull String phase, @Nullable Action action,
                          @Nullable Condition condition, @Nullable RegionIndex.Task task) {
            if (action == null) return;
            val params = new HashMap<String, Object>();
            params.put("regionId", region.id());
            params.put("regionAction", phase);
            params.put("regionWorld", region.world());
            params.put("guiManager", actions);
            params.put("effects", plugin.getEffects());
            params.put("schedulers", plugin.getSchedulers());
            if (task != null) {
                params.put("regionTaskId", task.id());
                if (task.scheduler() != null) params.put("schedulerId", task.scheduler());
            }
            val context = ActionContext.builder().caster(player).params(params).global(new HashMap<>()).build();
            try {
                if (condition != null && !condition.easyCheck(context)) return;
                if (task != null && (active != region || previous == null || !valid(previous)
                    || !new RegionTaskEvent(player, region.id(), region.world(), task.id(), task.scheduler()).call()
                    || active != region || !valid(previous))) return;
                action.eval(context).whenComplete((result, error) -> {
                    if (error != null) failed(region, phase, error);
                });
            } catch (RuntimeException error) {
                failed(region, phase, error);
            }
        }

        private void failed(@NonNull Region region, @NonNull String phase, @NonNull Throwable error) {
            plugin.getLogger().warning("区域 " + region.id() + " 的 " + phase + " 动作执行失败。" + error.getClass().getSimpleName());
        }
    }
}
