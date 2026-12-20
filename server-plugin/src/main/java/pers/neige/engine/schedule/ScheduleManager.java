package pers.neige.engine.schedule;

import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.event.ScheduleRefreshEvent;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.ActionContext;

@RequiredArgsConstructor
public final class ScheduleManager {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    private final @NonNull Map<String, CopyOnWriteArrayList<Subscription>> listeners = new ConcurrentHashMap<>();
    private volatile @NonNull Batch current = new Batch();
    private @Nullable ScheduledTask ticker;
    private boolean started;

    @RequiredArgsConstructor
    private static final class Subscription {
        final @NonNull Consumer<ScheduleRefreshEvent> callback;
        volatile boolean removed;
    }

    @RequiredArgsConstructor
    private static final class Clock {
        final @NonNull String id;
        final @NonNull Schedule schedule;
        final @Nullable Action action;
        volatile long last;
        volatile long next = Long.MAX_VALUE;
        volatile long count;
    }

    public static final class Batch {
        private final @NonNull Map<String, Clock> clocks = new LinkedHashMap<>();
        private final @NonNull PriorityQueue<Clock> pending = new PriorityQueue<>(
            Comparator.<Clock>comparingLong(clock -> clock.next).thenComparing(clock -> clock.id));

        public boolean contains(@NonNull String id) {
            return clocks.containsKey(id);
        }

        public long count(@NonNull String id) {
            val clock = clocks.get(id);
            return clock == null ? 0 : clock.count;
        }

        private void queue(@NonNull Clock clock, long now) {
            clock.next = clock.schedule.next(now, clock.count);
            if (clock.next != Long.MAX_VALUE) pending.add(clock);
        }
    }

    public @Nullable Batch prepareReload() {
        String id = "";
        try {
            val source = ConfigFolder.SCHEDULERS.load(plugin.getDataFolder().toPath());
            val batch = new Batch();
            for (val key : source.getKeys(false)) {
                id = key;
                val node = source.getConfigurationSection(id);
                if (node == null || node.contains("enabled") && !node.isBoolean("enabled")) {
                    throw new IOException("需要配置节和布尔 enabled");
                }
                if (!node.getBoolean("enabled", true)) continue;
                val schedule = Schedule.parse(node);
                val action = node.contains("actions") ? actions.compile(node.get("actions")) : null;
                batch.clocks.put(id, new Clock(id, schedule, action));
            }
            return batch;
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("定时器 " + id + " 加载失败，保留原配置。"
                + (error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName()));
            return null;
        }
    }

    public synchronized void start() {
        if (started) return;
        started = true;
        install(current);
    }

    public synchronized void install(@NonNull Batch batch) {
        if (ticker != null) ticker.cancel();
        ticker = null;
        if (started) {
            long now = System.currentTimeMillis();
            for (val clock : batch.clocks.values()) batch.queue(clock, now);
        }
        current = batch;
        if (!batch.pending.isEmpty()) {
            ticker = Bukkit.getGlobalRegionScheduler().runAtFixedRate(plugin, task -> {
                tick(batch);
                if (batch.pending.isEmpty()) task.cancel();
            }, 1L, 1L);
        }
    }

    public synchronized void close() {
        started = false;
        install(new Batch());
        listeners.clear();
    }

    public @NonNull List<String> ids() {
        return List.copyOf(current.clocks.keySet());
    }

    public long getExecutionCount(@NonNull String id) {
        return current.count(id);
    }

    public long getNextRefreshTime(@NonNull String id) {
        val clock = current.clocks.get(id);
        return clock == null ? Long.MAX_VALUE : clock.next;
    }

    public long getLastRefreshTime(@NonNull String id) {
        val clock = current.clocks.get(id);
        return clock == null ? 0 : clock.last;
    }

    /** Subscriptions follow the same ID across reloads. Run the returned handle to unsubscribe. */
    public @NonNull Runnable subscribe(@NonNull String id, @NonNull Consumer<ScheduleRefreshEvent> callback) {
        val subscription = new Subscription(callback);
        listeners.compute(id, (key, list) -> {
            if (list == null) list = new CopyOnWriteArrayList<>();
            list.add(subscription);
            return list;
        });
        return () -> listeners.computeIfPresent(id, (key, list) -> {
            subscription.removed = true;
            list.remove(subscription);
            return list.isEmpty() ? null : list;
        });
    }

    private void tick(@NonNull Batch batch) {
        long now = System.currentTimeMillis();
        while (batch == current && !batch.pending.isEmpty() && batch.pending.element().next <= now) {
            val clock = batch.pending.remove();
            clock.last = now;
            clock.count++;
            batch.queue(clock, now);
            val event = new ScheduleRefreshEvent(clock.id, now, clock.next, clock.count);
            Bukkit.getPluginManager().callEvent(event);
            if (current != batch) return;
            if (clock.action != null) {
                val params = new HashMap<String, Object>();
                params.put("schedulerId", clock.id);
                params.put("schedulerEvent", event);
                params.put("schedulers", this);
                params.put("guiManager", actions);
                try {
                    clock.action.eval(ActionContext.builder().params(params).global(new HashMap<>()).build())
                        .whenComplete((result, error) -> {
                            if (error != null) failed(clock, error);
                        });
                } catch (RuntimeException error) {
                    failed(clock, error);
                }
            }
            val callbacks = listeners.get(clock.id);
            if (callbacks == null) continue;
            for (val subscription : callbacks) {
                if (current != batch) return;
                if (subscription.removed) continue;
                try {
                    subscription.callback.accept(event);
                } catch (RuntimeException error) {
                    failed(clock, error);
                }
            }
        }
    }

    private void failed(@NonNull Clock clock, @NonNull Throwable error) {
        plugin.getLogger().warning("定时器 " + clock.id + " 执行失败。" + error.getClass().getSimpleName());
    }
}
