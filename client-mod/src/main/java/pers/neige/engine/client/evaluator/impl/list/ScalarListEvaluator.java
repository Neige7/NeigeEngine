package pers.neige.engine.client.evaluator.impl.list;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

/** Scalar YAML list semantics: the first non-null child wins. */
@Getter
public final class ScalarListEvaluator<T> extends Evaluator<T> {
    private final @NonNull List<Evaluator<T>> evaluators = new ArrayList<>();

    public ScalarListEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                               @NonNull List<?> values) {
        super(runtime, type);
        for (Object value : values) evaluators.add(EvaluatorFactory.create(runtime, type, value));
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        for (val evaluator : evaluators) {
            @Nullable T value = evaluator.get(context);
            if (value != null) return value;
        }
        return fallback;
    }
}
