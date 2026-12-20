package pers.neige.engine.client.node.impl;

import java.util.List;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public final class JavascriptParser extends NodeParser {
    public JavascriptParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "js"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        if (args.isEmpty()) return null;
        val section = context.section(args.get(0));
        if (!(section instanceof String script)) return unsupported(context);
        try {
            val value = context.screen().evaluatorRuntime().eval(script, context.bindings());
            return resolver.parseNested(String.valueOf(value), context);
        } catch (Throwable ignored) {
            return null;
        }
    }
}
