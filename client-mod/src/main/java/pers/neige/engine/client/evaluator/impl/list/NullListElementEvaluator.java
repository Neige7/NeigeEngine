package pers.neige.engine.client.evaluator.impl.list;

import java.util.ArrayList;
import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;

/** Explicit `{type: null}` list element, preserving one null item. */
@Getter
public final class NullListElementEvaluator<T> extends Evaluator<List<T>> {
    public NullListElementEvaluator(@NonNull ScriptRuntime runtime) {
        super(runtime, Evaluator.listType());
    }

    @Override public @NonNull List<T> getOrDefault(@NonNull EvaluationContext context,
                                                   @Nullable List<T> fallback) {
        List<T> result = new ArrayList<>();
        result.add(null);
        return result;
    }
}
