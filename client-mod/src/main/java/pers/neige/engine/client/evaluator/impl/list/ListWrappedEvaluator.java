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

/** Wraps a scalar evaluator as one list element. */
@Getter
public final class ListWrappedEvaluator<T> extends Evaluator<List<T>> {
    private final @NonNull Evaluator<T> evaluator;

    public ListWrappedEvaluator(@NonNull ScriptRuntime runtime, @NonNull Evaluator<T> evaluator) {
        super(runtime, Evaluator.listType());
        this.evaluator = evaluator;
    }

    @Override public @Nullable List<T> getOrDefault(@NonNull EvaluationContext context,
                                                    @Nullable List<T> fallback) {
        @Nullable T value = evaluator.get(context);
        if (value == null) return fallback;
        val result = new ArrayList<T>();
        result.add(value);
        return result;
    }

    @Override public @Nullable List<T> get(@NonNull EvaluationContext context) {
        @Nullable T value = evaluator.get(context);
        if (value == null) return new ArrayList<>();
        val result = new ArrayList<T>();
        result.add(value);
        return result;
    }
}
