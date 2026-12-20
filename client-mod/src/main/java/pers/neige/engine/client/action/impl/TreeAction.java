package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public abstract class TreeAction<T extends Comparable<?>> extends Action {
    enum TreeActionType { LOWER, FLOOR, HIGHER, CEILING }

    private final @NonNull TreeActionType actionType;
    private final @NonNull String globalId;
    private final @NonNull Action defaultAction;
    private final @NonNull Action matchAction;
    private final @NonNull TreeMap<T, Action> actions = new TreeMap<>();
    protected final @NonNull Evaluator<T> key;

    public TreeAction(@NonNull ActionManager manager, @NonNull Map<String, Object> config,
                      @NonNull Class<T> type) {
        super(manager);
        val rawType = ActionConfig.string(config, "action-type", "LOWER");
        TreeActionType selected;
        try { selected = rawType == null ? TreeActionType.LOWER : TreeActionType.valueOf(rawType.toUpperCase()); }
        catch (RuntimeException ignored) { selected = TreeActionType.LOWER; }
        actionType = selected;
        globalId = ActionConfig.string(config, "global-id", "key");
        defaultAction = manager.compile(config.get("default-action"));
        matchAction = manager.compile(config.get("match-action"));
        key = EvaluatorFactory.create(manager.runtime(), type, config.get("key"));
        val source = ActionConfig.map(config.get("actions"));
        if (source != null) for (val entry : source.entrySet()) {
            val parsed = cast(entry.getKey()); if (parsed != null) actions.put(parsed, manager.compile(entry.getValue()));
        }
    }

    @SuppressWarnings("unchecked")
    protected @Nullable T cast(@Nullable Object value) { return (T) value; }

    @NonNull java.util.concurrent.CompletableFuture<ActionResult> executeTree(@NonNull ActionContext context,
                                                                                @NonNull T value) {
        context.global().put(globalId, value);
        val entry = switch (actionType) {
            case LOWER -> actions.lowerEntry(value);
            case FLOOR -> actions.floorEntry(value);
            case HIGHER -> actions.higherEntry(value);
            case CEILING -> actions.ceilingEntry(value);
        };
        if (entry == null) return defaultAction.evalAsyncSafe(context);
        return matchAction.evalAsyncSafe(context).thenCompose(result -> result.isStop()
            ? java.util.concurrent.CompletableFuture.completedFuture(result)
            : entry.getValue().evalAsyncSafe(context));
    }

    @NonNull java.util.concurrent.CompletableFuture<ActionResult> defaultResult(@NonNull ActionContext context) {
        return defaultAction.evalAsyncSafe(context);
    }

    @Override public boolean canRunInOtherThread() {
        if (defaultAction.canRunInOtherThread() || matchAction.canRunInOtherThread()) return true;
        for (Action action : actions.values()) if (action.canRunInOtherThread()) return true;
        return false;
    }
}
