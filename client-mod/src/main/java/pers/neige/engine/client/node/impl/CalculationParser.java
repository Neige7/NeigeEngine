package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;

@Getter
public class CalculationParser extends NodeParser {
    private final @NonNull String id;

    public CalculationParser(@NonNull NodeResolver resolver) { this(resolver, "calculation"); }
    protected CalculationParser(@NonNull NodeResolver resolver, @NonNull String id) {
        super(resolver);
        this.id = id;
    }

    @Override public @NonNull String getId() { return id; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        int before = context.itemTextReads();
        val formula = getParsedValue(context, params, "formula");
        if (before != context.itemTextReads()) return "";
        return calculate(context, formula,
            getParsedValue(context, params, "fixed"), getParsedValue(context, params, "min"),
            getParsedValue(context, params, "max"), getParsedValue(context, params, "mode"));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        return calculate(context, value(args, 0), value(args, 1), value(args, 2),
            value(args, 3), value(args, 4));
    }

    private @Nullable String calculate(@NonNull EvaluationContext context, @Nullable String formula,
                                       @Nullable String fixedText, @Nullable String minText,
                                       @Nullable String maxText, @Nullable String mode) {
        if (formula == null || formula.isBlank()) return null;
        @Nullable Object value;
        try { value = context.screen().evaluatorRuntime().eval(formula, context.bindings()); }
        catch (Throwable ignored) { return null; }
        @Nullable Double numeric = NodeSupport.decimal(value);
        if (numeric == null) return null;
        var result = numeric;
        @Nullable Double min = NodeSupport.decimal(minText);
        @Nullable Double max = NodeSupport.decimal(maxText);
        if (min != null) result = Math.max(result, min);
        if (max != null) result = Math.min(result, max);
        @Nullable Integer fixed = fixedText == null || fixedText.isEmpty() ? 0 : NodeSupport.integer(fixedText);
        return fixed == null ? null : NodeSupport.rounded(result, fixed, NodeSupport.rounding(mode));
    }

    private static @Nullable String value(@NonNull List<String> values, int index) {
        return index < values.size() ? values.get(index) : null;
    }
}
