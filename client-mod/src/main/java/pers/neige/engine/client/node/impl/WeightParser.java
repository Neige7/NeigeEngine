package pers.neige.engine.client.node.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class WeightParser extends NodeParser {
    public WeightParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "weight"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return parse(context, NodeSupport.strings(params.get("values"), context, resolver));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        if (params.isEmpty()) return null;
        val values = new ArrayList<String>();
        val weights = new ArrayList<Double>();
        var total = 0D;
        for (val raw : params) {
            val separator = raw.indexOf("::");
            var weight = 1D;
            var value = raw;
            if (separator >= 0) {
                @Nullable Double parsed = NodeSupport.decimal(raw.substring(0, separator));
                weight = parsed == null ? 1 : parsed;
                value = raw.substring(separator + 2);
            }
            if (weight <= 0) continue;
            values.add(value);
            weights.add(weight);
            total += weight;
        }
        if (total <= 0 || values.isEmpty()) return null;
        double random = ThreadLocalRandom.current().nextDouble(total);
        for (int index = 0; index < values.size(); index++) {
            random -= weights.get(index);
            if (random <= 0) return resolver.parseNested(values.get(index), context);
        }
        return resolver.parseNested(values.get(values.size() - 1), context);
    }
}
