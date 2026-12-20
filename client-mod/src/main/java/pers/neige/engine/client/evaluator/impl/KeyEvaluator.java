package pers.neige.engine.client.evaluator.impl;

import java.util.LinkedHashMap;
import java.util.Map;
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
public final class KeyEvaluator<T> extends Evaluator<T> {
    private final @NonNull String globalId;
    private final @NonNull Evaluator<String> key;
    private final @NonNull Evaluator<T> defaultEvaluator;
    private final @NonNull Map<String, Evaluator<T>> evaluators = new LinkedHashMap<>();

    public KeyEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                        @NonNull Map<String, Object> config) {
        super(runtime, type);
        globalId = EvaluatorConfig.string(config, "global-id", "key");
        key = EvaluatorFactory.create(runtime, String.class, config.get("key"));
        defaultEvaluator = EvaluatorFactory.create(runtime, type, config.get("default-evaluator"));
        val source = EvaluatorConfig.map(config.get("evaluators"));
        if (source != null) for (val entry : source.entrySet()) {
            evaluators.put(entry.getKey(), EvaluatorFactory.create(runtime, type, entry.getValue()));
        }
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        val value = key.get(context);
        context.putGlobal(globalId, value);
        val evaluator = value == null ? defaultEvaluator : evaluators.getOrDefault(value, defaultEvaluator);
        return evaluator.getOrDefault(context, fallback);
    }
}
