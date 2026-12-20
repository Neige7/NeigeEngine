package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Reads the vanilla screen snapshot retained by an interface-cover GUI. */
public final class OriginalScreenParser extends NodeParser {
    public OriginalScreenParser(@NonNull NodeResolver resolver) {
        super(resolver);
    }

    @Override
    public @NonNull String getId() {
        return "original-screen";
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull Map<String, Object> params) {
        val key = first(context, params, "key", "property", "field");
        val argument = first(context, params, "value", "argument", "index", "slot");
        return context.screen().originalValue(key, argument);
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        val key = params.isEmpty() ? null : params.get(0);
        val argument = params.size() < 2 ? null : String.join("_", params.subList(1, params.size()));
        return context.screen().originalValue(key, argument);
    }

    private @Nullable String first(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                   @NonNull String... keys) {
        for (val key : keys) {
            if (params.containsKey(key)) return getParsedValue(context, params, key);
        }
        return null;
    }
}
