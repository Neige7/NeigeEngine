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

public class GaussianParser extends NodeParser {
    public GaussianParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "gaussian"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return handle(get(context, params, "base"), get(context, params, "spread"),
            params.containsKey("maxSpread") ? get(context, params, "maxSpread")
                : get(context, params, "max-spread"),
            get(context, params, "fixed"), get(context, params, "min"),
            get(context, params, "max"), get(context, params, "mode"));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        return handle(value(args, 0), value(args, 1), value(args, 2), value(args, 3),
            value(args, 4), value(args, 5), value(args, 6));
    }

    private @Nullable String handle(@Nullable String baseText, @Nullable String spreadText,
                                    @Nullable String maxSpreadText, @Nullable String fixedText,
                                    @Nullable String minText, @Nullable String maxText, @Nullable String mode) {
        @Nullable Double base = NodeSupport.decimal(baseText);
        @Nullable Double spread = NodeSupport.decimal(spreadText);
        @Nullable Double maxSpread = NodeSupport.decimal(maxSpreadText);
        if (base == null || spread == null || maxSpread == null) return null;
        val random = Math.max(-maxSpread,
            Math.min(maxSpread, ThreadLocalRandom.current().nextGaussian() * spread));
        var result = base * (1 + random);
        @Nullable Double min = NodeSupport.decimal(minText);
        @Nullable Double max = NodeSupport.decimal(maxText);
        if (min != null) result = Math.max(result, min);
        if (max != null) result = Math.min(result, max);
        @Nullable Integer fixed = fixedText == null || fixedText.isEmpty() ? 0 : NodeSupport.integer(fixedText);
        return fixed == null ? null : NodeSupport.rounded(result, fixed, NodeSupport.rounding(mode));
    }

    private @Nullable String get(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                @NonNull String key) {
        @Nullable String value = getParsedValue(context, params, key);
        return value == null ? null : value;
    }

    private @Nullable String value(@NonNull List<String> values, int index) {
        return index < values.size() ? values.get(index) : null;
    }
}
