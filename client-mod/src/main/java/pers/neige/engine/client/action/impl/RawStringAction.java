package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class RawStringAction extends Action {
    private final @NonNull String action;
    private final @NonNull String key;
    private final @NonNull String content;

    public RawStringAction(@NonNull ActionManager manager, @NonNull String action, @NonNull String key,
                           @NonNull String content) {
        super(manager); this.action = action; this.key = key; this.content = content;
    }

    @Override public @NonNull ActionType getType() { return ActionType.RAW_STRING; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return manager.runHandler(key, context, content);
    }

    @Override public boolean canRunInOtherThread() {
        return manager.handlerAsyncSafe(key);
    }
}
