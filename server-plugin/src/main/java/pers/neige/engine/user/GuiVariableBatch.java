package pers.neige.engine.user;

import java.util.Map;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

/** Owned by one GUI instance on the player's region. Never shared across a reopen. */
public final class GuiVariableBatch {
    private final @NonNull Map<String, String> values;
    private final boolean compare;
    private @Nullable Map<String, String> published;
    private int pendingTick;
    private @Nullable Runnable pending;

    GuiVariableBatch(@NonNull Map<String, String> values, @Nullable Map<String, String> initial) {
        this.values = values;
        this.compare = initial != null;
        this.published = initial;
    }

    public void set(int tick, @NonNull String key, @NonNull String value, @NonNull Consumer<Runnable> nextTick,
                    @NonNull Runnable send) {
        // Another entity task may write in the new tick before our scheduled flush gets to run.
        if (pending != null && pendingTick != tick) publish(false);
        values.put(key, value);
        if (pending != null) return;
        pendingTick = tick;
        pending = send;
        nextTick.accept(() -> {
            if (pendingTick == tick) publish(false);
        });
    }

    public void flush() {
        // Component interactions and post replies are explicit synchronization barriers.
        publish(true);
    }

    private void publish(boolean force) {
        val send = pending;
        pending = null;
        if (send == null) return;
        if (compare) {
            if (!force && published != null && published.equals(values)) return;
            // A plugin may have changed another entry through the public variables map.
            published = Map.copyOf(values);
        }
        try {
            send.run();
        } catch (RuntimeException | Error failure) {
            invalidate();
            throw failure;
        }
    }

    /** A retried open can expose a value from the middle of a batch. */
    @ApiStatus.Internal
    public void invalidate() {
        published = null;
    }

    public void discard() {
        pending = null;
        invalidate();
    }
}
