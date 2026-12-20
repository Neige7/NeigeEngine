package pers.neige.engine.client.effect.input;

import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.ActionScope;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientEventCommand;

/** One catalog per negotiated session. All state except asynchronous Action completion belongs to the client thread. */
public final class ClientEvents {
    private final @NonNull Map<String, Listener> listeners = new LinkedHashMap<>();
    private final @NonNull Map<String, List<Listener>> byEvent = new HashMap<>();
    private final @NonNull Map<String, Long> unloads = new HashMap<>();
    private boolean unloading;
    private long tick;
    private int depth;

    public void load(@Nullable NbtCompound definitions, @NonNull ActionManager manager, @NonNull KeySession session) {
        clear("reload");
        if (definitions == null || definitions.values().size() > 128) return;
        for (val id : definitions.values().keySet()) {
            val data = definitions.getCompound(id);
            val listener = new Listener(id, data, manager, session);
            listeners.put(id, listener);
            byEvent.computeIfAbsent(listener.event, ignored -> new ArrayList<>()).add(listener);
        }
        fire("ready", "", "");
    }

    public void clear(@NonNull String reason) {
        listeners.values().forEach(listener -> listener.unsubscribe(reason));
        listeners.clear();
        byEvent.clear();
        tick = 0;
    }

    public boolean control(@NonNull String input) {
        if (unloading) return false;
        val command = ClientEventCommand.parse(input);
        if (command == null) return false;
        if ("emit".equals(command.operation())) {
            if (depth >= 16) return false;
            fire("signal", command.name(), command.value());
            return true;
        }
        val listener = listeners.get(command.name());
        if (listener == null || listener.action == null) return false;
        switch (command.operation()) {
            case "subscribe" -> listener.subscribed = true;
            case "unsubscribe" -> listener.unsubscribe("unsubscribe");
            case "cancel" -> listener.cancel();
        }
        return true;
    }

    public void fire(@NonNull String event, @NonNull String source, @NonNull String value) {
        val matches = byEvent.get(event);
        if (matches == null) return;
        depth++;
        try {
            for (val listener : matches) {
                if (listener.subscribed && (listener.source.isEmpty() || listener.source.equals(source))) listener.accept(value);
            }
        } finally {
            depth--;
        }
    }

    public void tick() {
        if (listeners.isEmpty()) return;
        tick++;
        for (val listener : listeners.values()) listener.advance();
        if (byEvent.containsKey("tick")) fire("tick", "", Long.toString(tick));
    }

    public @NonNull JsonObject state() {
        val state = new JsonObject();
        val entries = new JsonObject();
        int subscribed = 0, pending = 0, running = 0;
        for (val listener : listeners.values()) {
            if (listener.subscribed) subscribed++;
            if (listener.pending != null) pending++;
            if (listener.scope != null) running++;
            entries.add(listener.id, listener.state());
        }
        state.addProperty("subscriptions", subscribed);
        state.addProperty("pending", pending);
        state.addProperty("running", running);
        state.addProperty("tick", tick);
        val totals = new JsonObject();
        unloads.forEach(totals::addProperty);
        state.add("unloads", totals);
        state.add("listeners", entries);
        return state;
    }

    private final class Listener {
        private final @NonNull String id, event, source;
        private final @Nullable Action action, unload;
        private final @NonNull KeySession session;
        private final int throttle, debounce, delay;
        private boolean subscribed;
        private long next, due;
        private @Nullable String pending;
        private @Nullable ActionScope scope;
        private @Nullable CompletableFuture<ActionResult> future;
        private int started, completed, failed, cancelled, throttled, debounced;
        private @NonNull String lastValue = "", error = "";

        Listener(@NonNull String id, @NonNull NbtCompound data, @NonNull ActionManager manager, @NonNull KeySession session) {
            this.id = id;
            this.session = session;
            event = data.getString("event", "");
            source = data.getString("source", "");
            subscribed = data.getBoolean("auto-subscribe", true);
            throttle = data.getInt("throttle-ticks", 0);
            debounce = data.getInt("debounce-ticks", 0);
            delay = data.getInt("delay-ticks", 0);
            Action compiled = null, cleanup = null;
            try {
                if (data.contains("unload-actions")) {
                    cleanup = manager.runtime().requireValidScripts(() -> manager.compile(data.get("unload-actions").toJava()));
                }
                compiled = manager.runtime().requireValidScripts(() -> manager.compile(data.get("actions").toJava()));
            } catch (RuntimeException invalid) {
                error = invalid.getClass().getSimpleName();
                failed++;
                subscribed = false;
            }
            action = compiled;
            unload = cleanup;
        }

        void accept(@NonNull String value) {
            if (tick < next || scope != null || pending != null && debounce == 0) {
                throttled++;
                return;
            }
            next = tick + throttle;
            if (delay == 0 && debounce == 0) {
                start(value);
            } else {
                if (pending != null) debounced++;
                pending = value;
                due = tick + delay + debounce;
            }
        }

        void advance() {
            if (scope != null) {
                scope.tick();
                settle();
            }
            if (pending != null && tick >= due) {
                val value = pending;
                pending = null;
                start(value);
            }
        }

        private void start(@NonNull String value) {
            val current = new ActionScope();
            scope = current;
            lastValue = value;
            started++;
            val task = action.evalAsyncSafe(new ActionContext(session, id, event, value, current));
            // A synchronous action can unsubscribe its own listener.
            if (current != scope) {
                task.cancel(false);
                return;
            }
            future = task;
            settle();
        }

        private void settle() {
            if (future == null || !future.isDone()) return;
            if (future.isCompletedExceptionally() || !scope.getFailure().isEmpty()) {
                failed++;
                error = scope.getFailure().isEmpty() ? "async-failure" : scope.getFailure();
            } else completed++;
            scope.cancel();
            future = null;
            scope = null;
        }

        void cancel() {
            if (pending != null || scope != null) cancelled++;
            pending = null;
            next = 0;
            if (scope != null) scope.cancel();
            if (future != null) future.cancel(false);
            future = null;
            scope = null;
        }

        void unsubscribe(@NonNull String reason) {
            if (!subscribed) return;
            subscribed = false;
            cancel();
            if (unload == null) return;
            // Only synchronous cleanup may run while this session's nodes and resources still exist.
            val cleanup = new ActionScope();
            unloading = true;
            try {
                val task = unload.evalAsyncSafe(new ActionContext(session, id, "unload", reason, cleanup));
                if (task.isDone() && !task.isCompletedExceptionally() && cleanup.getFailure().isEmpty()) {
                    unloads.merge(reason, 1L, Long::sum);
                } else {
                    task.cancel(false);
                    unloads.merge("failed", 1L, Long::sum);
                }
            } finally {
                cleanup.cancel();
                unloading = false;
            }
        }

        @NonNull JsonObject state() {
            val result = new JsonObject();
            result.addProperty("subscribed", subscribed);
            result.addProperty("pending", pending != null);
            result.addProperty("running", scope != null);
            result.addProperty("started", started);
            result.addProperty("completed", completed);
            result.addProperty("failed", failed);
            result.addProperty("cancelled", cancelled);
            result.addProperty("throttled", throttled);
            result.addProperty("debounced", debounced);
            result.addProperty("last-value", lastValue);
            result.addProperty("error", error);
            return result;
        }
    }
}
