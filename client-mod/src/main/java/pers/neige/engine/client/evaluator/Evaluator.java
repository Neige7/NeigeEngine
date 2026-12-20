package pers.neige.engine.client.evaluator;

import java.util.List;
import lombok.Getter;
import lombok.NonNull;
import pers.neige.engine.client.action.ScriptRuntime;
import org.jetbrains.annotations.Nullable;

/** Public Evaluator abstraction shared by the client component and action layers. */
@Getter
public class Evaluator<T> {
    protected final @NonNull ScriptRuntime runtime;
    protected final @NonNull Class<T> type;

    protected Evaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type) {
        this.runtime = runtime;
        this.type = type;
    }

    @Nullable
    public T get(@NonNull EvaluationContext context) {
        return getOrDefault(context, null);
    }

    @Nullable
    public T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        return fallback;
    }

    @SuppressWarnings("unchecked")
    @NonNull
    public static <E> Class<List<E>> listType() {
        return (Class<List<E>>) (Class<?>) List.class;
    }

}
