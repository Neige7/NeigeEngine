package pers.neige.engine.client.evaluator.impl;

import java.util.Map;
import java.util.TreeMap;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorConfig;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class TreeEvaluator<T> extends Evaluator<T> {
    private final boolean integer;
    private final @NonNull String actionType;
    private final @NonNull String globalId;
    private final @NonNull Evaluator<? extends Number> value;
    private final @NonNull Evaluator<T> defaultEvaluator;
    private final @NonNull TreeMap<Double, Evaluator<T>> evaluators = new TreeMap<>();

    public TreeEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                         @NonNull Map<String, Object> config, boolean integer) {
        super(runtime, type);
        this.integer = integer;
        actionType = EvaluatorConfig.string(config, "action-type", "LOWER").toUpperCase(java.util.Locale.ROOT);
        globalId = EvaluatorConfig.string(config, "global-id", "key");
        value = integer
            ? EvaluatorFactory.create(runtime, Integer.class, config.get("value"))
            : EvaluatorFactory.create(runtime, Double.class, config.get("value"));
        defaultEvaluator = EvaluatorFactory.create(runtime, type, config.get("default-evaluator"));
        val source = EvaluatorConfig.map(config.get("evaluators"));
        if (source != null) for (val entry : source.entrySet()) {
            @Nullable Double key = EvaluatorConfig.decimal(entry.getKey());
            if (key != null) evaluators.put(key, EvaluatorFactory.create(runtime, type, entry.getValue()));
        }
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        val number = value.get(context);
        if (number == null) return defaultEvaluator.getOrDefault(context, fallback);
        val current = integer ? number.intValue() : number.doubleValue();
        context.putGlobal(globalId, integer ? (int) current : current);
        val entry = switch (actionType) {
            case "FLOOR" -> evaluators.floorEntry(current);
            case "HIGHER" -> evaluators.higherEntry(current);
            case "CEILING" -> evaluators.ceilingEntry(current);
            default -> evaluators.lowerEntry(current);
        };
        return entry == null ? defaultEvaluator.getOrDefault(context, fallback)
            : entry.getValue().getOrDefault(context, fallback);
    }
}
