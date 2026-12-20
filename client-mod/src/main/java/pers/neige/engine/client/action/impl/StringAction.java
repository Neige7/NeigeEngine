package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class StringAction extends Action {
    private final @NonNull String action;
    private final @NonNull String key;
    private final @NonNull String content;

    public StringAction(@NonNull ActionManager manager, @NonNull String action, @NonNull String key,
                        @NonNull String content) {
        super(manager); this.action = action; this.key = key; this.content = content;
    }

    @Override public @NonNull ActionType getType() { return ActionType.STRING; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return manager.runHandler(key, context, manager.parseNode(content, context));
    }

    @Override public boolean canRunInOtherThread() {
        return manager.handlerAsyncSafe(key);
    }

    @NonNull String action() { return action; }
    @NonNull String key() { return key; }
    @NonNull String content() { return content; }
}
