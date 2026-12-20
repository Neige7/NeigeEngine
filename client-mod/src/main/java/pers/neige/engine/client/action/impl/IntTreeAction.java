package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

public final class IntTreeAction extends TreeAction<Integer> {
    public IntTreeAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager, config, Integer.class);
    }
    @Override public @NonNull ActionType getType() { return ActionType.INT_TREE; }
    @Override protected @Nullable Integer cast(@Nullable Object value) {
        try { return Integer.valueOf(String.valueOf(value)); }
        catch (NumberFormatException ignored) {
            try { return (int) Double.parseDouble(String.valueOf(value)); }
            catch (NumberFormatException ignoredAgain) { return null; }
        }
    }
    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        @Nullable Integer value = key.get(manager.evaluation(context));
        return value == null ? defaultResult(context) : executeTree(context, value);
    }
}
