package pers.neige.engine.client.evaluator.impl;

import java.util.List;
import java.util.concurrent.ThreadLocalRandom;
import javax.script.CompiledScript;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.val;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

/** Shared implementation details for the concrete evaluator classes. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class EvaluatorSupport {

    @Nullable
    public static CompiledScript compile(@NonNull ScriptRuntime runtime, @Nullable Object source) {
        if (source == null) return null;
        try { return runtime.compile(String.valueOf(source)); }
        catch (Exception ignored) { return null; }
    }

    public static boolean condition(@Nullable CompiledScript script, @NonNull EvaluationContext context) {
        if (script == null) return false;
        try {
            val value = script.eval(context.bindings());
            return value instanceof Boolean booleanValue
                ? booleanValue : Boolean.parseBoolean(String.valueOf(value));
        } catch (Throwable ignored) {
            return false;
        }
    }

    @Nullable
    public static <T> T choose(@NonNull List<WeightedValue<T>> entries, double total,
                               @NonNull EvaluationContext context, @Nullable T fallback) {
        if (entries.isEmpty() || total <= 0) return fallback;
        if (entries.size() == 1) return entries.get(0).evaluator().getOrDefault(context, fallback);
        double random = ThreadLocalRandom.current().nextDouble(total);
        for (val entry : entries) {
            random -= entry.weight();
            if (random <= 0) return entry.evaluator().getOrDefault(context, fallback);
        }
        return entries.get(entries.size() - 1).evaluator().getOrDefault(context, fallback);
    }

    public static double number(@Nullable Number value, double fallback) {
        return value == null ? fallback : value.doubleValue();
    }
}
