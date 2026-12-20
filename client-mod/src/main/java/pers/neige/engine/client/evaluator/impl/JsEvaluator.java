package pers.neige.engine.client.evaluator.impl;

import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;

@Getter
public final class JsEvaluator<T> extends Evaluator<T> {
    private final @NonNull EvaluatorFactory.ValueConverter<T> converter;
    private final @Nullable CompiledScript script;

    public JsEvaluator(@NonNull ScriptRuntime runtime, @NonNull Class<T> type, @Nullable String source,
                       @NonNull EvaluatorFactory.ValueConverter<T> converter) {
        super(runtime, type);
        this.converter = converter;
        script = EvaluatorSupport.compile(runtime, source == null ? "" : source);
    }

    @Override public @Nullable T getOrDefault(@NonNull EvaluationContext context, @Nullable T fallback) {
        if (script == null) return fallback;
        try {
            @Nullable T result = converter.convert(script.eval(context.bindings()));
            return result == null ? fallback : result;
        } catch (Throwable error) {
            context.screen().recordClientEvent("client-evaluator-error:" + context.componentId());
            return fallback;
        }
    }
}
