package pers.neige.engine.client.node.impl;

import java.util.List;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Explicit variable node; the shorter {@code <key>} form remains supported. */
public final class VarParser extends NodeParser {
    public VarParser(@NonNull NodeResolver resolver) {
        super(resolver);
    }

    @Override
    public @NonNull String getId() {
        return "var";
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        if (params == null || params.isEmpty()) return null;
        val literal = context.tooltipText(params.get(0));
        if (literal != null) return literal;
        val value = context.variable(params.get(0));
        return value == null ? null : resolver.parseNested(String.valueOf(value), context);
    }
}
