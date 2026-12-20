package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.concurrent.CompletableFuture;
import java.util.function.BiFunction;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class JavaAction extends Action {
    private final @NonNull BiFunction<ActionManager, ActionContext, CompletableFuture<ActionResult>> function;
    private final boolean asyncSafe;

    public JavaAction(@NonNull ActionManager manager,
                      @NonNull BiFunction<ActionManager, ActionContext, CompletableFuture<ActionResult>> function) {
        this(manager, true, function);
    }

    public JavaAction(@NonNull ActionManager manager, boolean asyncSafe,
                      @NonNull BiFunction<ActionManager, ActionContext, CompletableFuture<ActionResult>> function) {
        super(manager); this.function = function;
        this.asyncSafe = asyncSafe;
    }
    @Override public @NonNull ActionType getType() { return ActionType.JAVA; }
    @Override protected @NonNull CompletableFuture<ActionResult> evalAction(@NonNull ActionContext context) {
        return function.apply(manager, context);
    }
    @Override public boolean canRunInOtherThread() { return asyncSafe; }
}
