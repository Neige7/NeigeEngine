package pers.neige.engine.client.evaluator.impl;

import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;

/** Normalizes evaluator results at the public boundary of a requested value type. */
@Getter
public final class TypeSafeEvaluator<T> extends Evaluator<T> {
    private final @NonNull Evaluator<?> delegate;

    public TypeSafeEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type,
                             @NonNull Evaluator<?> delegate) {
        super(runtime, type);
        this.delegate = delegate;
    }

    @Override
    public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        val value = delegate.get(context);
        if (value == null) return fallback;
        if (type.isInstance(value)) return type.cast(value);
        if (value instanceof Number number) {
            val converted = type == Integer.class ? number.intValue()
                : type == Long.class ? number.longValue()
                : type == Double.class ? number.doubleValue()
                : type == Float.class ? number.floatValue()
                : value;
            if (type.isInstance(converted)) return type.cast(converted);
        }
        if (type == String.class) return type.cast(String.valueOf(value));
        if (type == Boolean.class && value instanceof String string) {
            if ("true".equalsIgnoreCase(string)) return type.cast(Boolean.TRUE);
            if ("false".equalsIgnoreCase(string)) return type.cast(Boolean.FALSE);
        }
        return fallback;
    }
}
