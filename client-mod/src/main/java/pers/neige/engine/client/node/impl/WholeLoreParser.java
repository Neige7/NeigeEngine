package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class WholeLoreParser extends ComponentValueParser {
    public WholeLoreParser(@NonNull NodeResolver resolver) { super(resolver, "whole_lore", "item-lore"); }

    @Override public @NonNull String parse(@NonNull EvaluationContext context) {
        val value = context.variable("item-lore");
        return value == null ? "" : String.valueOf(value);
    }
}
