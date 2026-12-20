package pers.neige.engine.client.evaluator.impl.list;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

/** ListEvaluator semantics: scalar children are flattened and ordinary nulls skipped. */
@Getter
public final class ListValueEvaluator<T> extends Evaluator<List<T>> {
    private final @NonNull Class<T> elementType;
    private final @NonNull List<?> values;

    public ListValueEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> elementType,
                              @NonNull List<?> values) {
        super(runtime, Evaluator.listType());
        this.elementType = elementType;
        this.values = values;
    }

    @Override public @Nullable List<T> getOrDefault(@NonNull EvaluationContext context,
                                                    @Nullable List<T> fallback) {
        val result = new ArrayList<T>();
        for (Object value : values) {
            if (isExplicitNull(value)) {
                result.add(null);
                continue;
            }
            @Nullable T current = EvaluatorFactory.create(runtime, elementType, value).get(context);
            if (current != null) result.add(current);
        }
        return result;
    }

    private static boolean isExplicitNull(@Nullable Object value) {
        if (!(value instanceof Map<?, ?> map) || !map.containsKey("type")) return false;
        val type = map.get("type");
        return type == null || "null".equalsIgnoreCase(String.valueOf(type));
    }
}
