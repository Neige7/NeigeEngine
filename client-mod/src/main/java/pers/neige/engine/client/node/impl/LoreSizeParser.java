package pers.neige.engine.client.node.impl;

import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class LoreSizeParser extends ComponentValueParser {
    public LoreSizeParser(@NonNull NodeResolver resolver) { super(resolver, "lore_size", "item-lore-size"); }

    @Override public @Nullable String parse(@NonNull EvaluationContext context) {
        val value = context.variable("item-lore-size");
        return value == null ? null : String.valueOf(value);
    }
}
