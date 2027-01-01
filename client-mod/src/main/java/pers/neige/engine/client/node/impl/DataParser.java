package pers.neige.engine.client.node.impl;

import java.util.Map;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;

public final class DataParser extends NodeParser {
    public DataParser(@NonNull NodeResolver resolver) { super(resolver); }

    @Override public @NonNull String getId() { return "data"; }
    @Override public @NonNull String parse(@NonNull EvaluationContext context) { return ""; }

    // Keep the overload discoverable via getDeclaredMethod without adding a map syntax.
    @Override public @NonNull String parse(@NonNull EvaluationContext context,
                                           @NonNull Map<String, Object> params) {
        return parse(context);
    }

    @Override public @NonNull String parse(@NonNull EvaluationContext context, @Nullable String params) {
        return context.itemValue(true, params);
    }
}
