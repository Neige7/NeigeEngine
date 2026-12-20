package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class ListAction extends Action {
    private final @NonNull List<Action> actions = new ArrayList<>();

    public ListAction(@NonNull ActionManager manager, @NonNull List<?> input) {
        super(manager);
        for (Object element : input) actions.add(manager.compile(element));
    }

    @Override public @NonNull ActionType getType() { return ActionType.LIST; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        return manager.execute(actions, context);
    }

    @Override public boolean canRunInOtherThread() {
        for (Action action : actions) if (action.canRunInOtherThread()) return true;
        return false;
    }

    @NonNull List<Action> actions() { return actions; }
}
