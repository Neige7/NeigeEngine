package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class WhenParser extends NodeParser {
    public WhenParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "when"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        @Nullable String value = getParsedValue(context, params, "value");
        val raw = params.get("conditions");
        if (!(raw instanceof List<?> conditions)) return null;
        @Nullable Object previous = context.sectionCache().get("value");
        boolean wrote = value != null;
        if (wrote) context.sectionCache().put("value", value);
        try {
            for (val entry : conditions) {
                val condition = toMap(entry);
                if (condition == null) return resolver.parseNested(String.valueOf(entry), context);
                val conditionObject = condition.get("condition");
                if (conditionObject != null && !(conditionObject instanceof String)) continue;
                @Nullable String source = conditionObject == null ? null : String.valueOf(conditionObject);
                if (source == null || source.isBlank() || evaluate(source, context, value)) {
                    return resolver.parseNested(String.valueOf(condition.get("result")), context);
                }
            }
            return null;
        } finally {
            if (wrote) {
                if (previous == null) context.sectionCache().remove("value");
                else context.sectionCache().put("value", previous);
            }
        }
    }

    private boolean evaluate(@NonNull String source, @NonNull EvaluationContext context,
                             @Nullable String value) {
        try {
            val bindings = context.bindings();
            bindings.put("value", value);
            bindings.put("cache", context.sectionCache());
            bindings.put("sections", context.sections());
            val result = context.screen().evaluatorRuntime().eval(source, bindings);
            return result instanceof Boolean booleanValue
                ? booleanValue : Boolean.parseBoolean(String.valueOf(result));
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static @Nullable Map<String, Object> toMap(@Nullable Object value) {
        if (!(value instanceof Map<?, ?> raw)) return null;
        val result = new java.util.LinkedHashMap<String, Object>();
        for (val entry : raw.entrySet()) result.put(String.valueOf(entry.getKey()), entry.getValue());
        return result;
    }
}
