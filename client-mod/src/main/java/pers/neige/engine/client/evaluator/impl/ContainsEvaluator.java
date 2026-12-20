package pers.neige.engine.client.evaluator.impl;

import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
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
public final class ContainsEvaluator<T> extends Evaluator<T> {
    private final @NonNull String globalId;
    private final @NonNull Evaluator<String> key;
    private final @NonNull Evaluator<T> defaultEvaluator;
    private final @NonNull Evaluator<T> containsEvaluator;
    private final @NonNull Set<String> elements;

    public ContainsEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                             @NonNull Map<String, Object> config) {
        super(runtime, type);
        globalId = EvaluatorConfig.string(config, "global-id", "key");
        key = EvaluatorFactory.create(runtime, String.class, config.get("key"));
        defaultEvaluator = EvaluatorFactory.create(runtime, type, config.get("default-evaluator"));
        containsEvaluator = EvaluatorFactory.create(runtime, type, config.get("contains-evaluator"));
        val values = new LinkedHashSet<String>();
        for (Object value : EvaluatorConfig.list(config.get("elements"))) values.add(String.valueOf(value));
        elements = values;
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        val value = key.get(context);
        context.putGlobal(globalId, value);
        return (elements.contains(value) ? containsEvaluator : defaultEvaluator).getOrDefault(context, fallback);
    }
}
