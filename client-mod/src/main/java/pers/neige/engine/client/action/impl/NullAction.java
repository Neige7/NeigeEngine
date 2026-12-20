package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.concurrent.CompletableFuture;
import lombok.NonNull;

public final class NullAction extends Action {
    public NullAction(@NonNull ActionManager manager) { super(manager); }
    @Override public @NonNull ActionType getType() { return ActionType.NULL; }
    @Override protected @NonNull CompletableFuture<ActionResult> evalAction(@NonNull ActionContext context) {
        return CompletableFuture.completedFuture(ActionResult.SUCCESS);
    }
}
