package pers.neige.engine.client.action;

import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Result of a client action, including NI's labelled stop semantics. */
@Getter
public final class ActionResult implements Comparable<ActionResult> {
    public enum Type { SUCCESS, STOP }

    public static final @NonNull ActionResult SUCCESS = new ActionResult(Type.SUCCESS, null, 0);
    public static final @NonNull ActionResult STOP = new ActionResult(Type.STOP, null, 1);

    private final @NonNull Type type;
    private final @Nullable String label;
    private final int priority;

    private ActionResult(@NonNull Type type, @Nullable String label, int priority) {
        this.type = type;
        this.label = label;
        this.priority = priority;
    }

    @NonNull
    public static ActionResult stop(@Nullable String label) {
        return stop(label, 1);
    }

    @NonNull
    public static ActionResult stop(@Nullable String label, int priority) {
        if (label == null && priority == 1) return STOP;
        return new ActionResult(Type.STOP, label, priority);
    }

    @NonNull
    public static ActionResult from(@Nullable Object value) {
        if (value instanceof ActionResult result) return result;
        if (value instanceof Boolean booleanValue && !booleanValue) return STOP;
        return SUCCESS;
    }

    @NonNull
    public Type type() { return type; }

    @Nullable
    public String label() { return label; }

    public int priority() { return priority; }

    public boolean isStop() { return type == Type.STOP; }

    @Override
    public int compareTo(@NonNull ActionResult other) {
        return Integer.compare(priority, other.priority);
    }
}
