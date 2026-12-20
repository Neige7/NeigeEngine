package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

public final class DoubleTreeAction extends TreeAction<Double> {
    public DoubleTreeAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config) {
        super(manager, config, Double.class);
    }
    @Override public @NonNull ActionType getType() { return ActionType.DOUBLE_TREE; }
    @Override protected @Nullable Double cast(@Nullable Object value) {
        try { return Double.valueOf(String.valueOf(value)); }
        catch (NumberFormatException ignored) { return null; }
    }
    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) {
        @Nullable Double value = key.get(manager.evaluation(context));
        return value == null ? defaultResult(context) : executeTree(context, value);
    }
}
