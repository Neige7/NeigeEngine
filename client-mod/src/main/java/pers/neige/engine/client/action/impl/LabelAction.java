package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class LabelAction extends Action {
    private final @NonNull String label;
    private final @NonNull Action actions;

    public LabelAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager);
        label = ActionConfig.string(config, "label", "label");
        actions = manager.compile(config.get("actions"));
    }

    @Override public @NonNull ActionType getType() { return ActionType.LABEL; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return actions.evalAsyncSafe(context).thenApply(result ->
            result.isStop() && label.equals(result.label()) ? ActionResult.SUCCESS : result);
    }

    @Override public boolean canRunInOtherThread() {
        return actions.canRunInOtherThread();
    }
}
