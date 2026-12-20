package pers.neige.engine.client.node.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class FormatParser extends NodeParser {
    public FormatParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "format"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        val values = new ArrayList<String>();
        values.add(value(getParsedValue(context, params, "value")));
        values.add(value(getParsedValue(context, params, "format")));
        values.add(value(getParsedValue(context, params, "mode")));
        return NodeSupport.format(values);
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        return NodeSupport.format(params);
    }

    private static @NonNull String value(@Nullable String value) {
        return value == null ? "" : value;
    }
}
