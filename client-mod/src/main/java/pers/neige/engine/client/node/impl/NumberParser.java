package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class NumberParser extends NodeParser {
    public NumberParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "number"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return handle(getParsedValue(context, params, "min"), getParsedValue(context, params, "max"),
            getParsedValue(context, params, "fixed"), getParsedValue(context, params, "mode"));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        return handle(value(params, 0), value(params, 1), value(params, 2), value(params, 3));
    }

    private @Nullable String handle(@Nullable String minText, @Nullable String maxText,
                                    @Nullable String fixedText, @Nullable String mode) {
        @Nullable Double min = NodeSupport.decimal(minText);
        @Nullable Double max = NodeSupport.decimal(maxText);
        if (min == null || max == null) return null;
        val value = min >= max ? min : ThreadLocalRandom.current().nextDouble(min, max);
        @Nullable Integer fixed = fixedText == null || fixedText.isEmpty() ? 0 : NodeSupport.integer(fixedText);
        return fixed == null ? null : NodeSupport.rounded(value, fixed, NodeSupport.rounding(mode));
    }

    private static @Nullable String value(@NonNull List<String> values, int index) {
        return index < values.size() ? values.get(index) : null;
    }
}
