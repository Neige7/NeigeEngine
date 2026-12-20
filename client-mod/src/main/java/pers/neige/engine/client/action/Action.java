package pers.neige.engine.client.action;

import java.util.Arrays;
import java.util.concurrent.CompletableFuture;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/**
 * Client-side counterpart of the NeigeItems Action base class.
 *
 * <p>Actions are compiled recursively by {@link ActionManager}; subclasses only
 * describe their data and delegate execution to the manager so the ordering and result
 * rules remain identical for every action kind.</p>
 */
@Getter
public abstract class Action {
    protected final @NonNull ActionManager manager;

    protected Action(@NonNull ActionManager manager) {
        this.manager = manager;
    }

    @NonNull
    public ActionType getType() {
        return ActionType.UNKNOWN;
    }

    /** Executes the action body on the thread selected by {@link ActionManager}. */
    @NonNull
    protected abstract CompletableFuture<ActionResult> evalAction(@NonNull ActionContext context) throws Exception;

    /** NI-compatible asynchronous action entry point. */
    @NonNull
    public final CompletableFuture<ActionResult> eval(@NonNull ActionContext context) {
        return evalAsyncSafe(context.copy());
    }

    /** Executes without cloning; used by composite actions after their own context preparation. */
    @NonNull
    public final CompletableFuture<ActionResult> evalAsyncSafe(@NonNull ActionContext context) {
        return manager.evalAsyncSafe(this, context);
    }

    /** Whether this action may run away from the client thread. */
    public boolean canRunInOtherThread() {
        return true;
    }

    @NonNull
    public Action insertBefore(@Nullable Object action) {
        return manager.compile(Arrays.asList(action, this));
    }

    @NonNull
    public Action insertAfter(@Nullable Object action) {
        return manager.compile(Arrays.asList(this, action));
    }
}
