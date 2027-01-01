package pers.neige.engine.client.node.impl;

import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class InheritParser extends NodeParser {
    public InheritParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "inherit"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        int before = context.itemTextReads();
        val template = getParsedValue(context, params, "template");
        return before == context.itemTextReads() ? handle(context, template) : "";
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @Nullable String params) {
        return handle(context, params);
    }

    private @Nullable String handle(@NonNull EvaluationContext context, @Nullable String template) {
        if (template == null) {
            warning("inherit node requires template");
            return null;
        }
        val clone = context.withSectionCache(new java.util.LinkedHashMap<>());
        return resolver.parseNodeSpec(template, clone);
    }
}
