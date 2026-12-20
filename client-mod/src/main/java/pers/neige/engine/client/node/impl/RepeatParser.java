package pers.neige.engine.client.node.impl;

import java.util.Collections;
import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class RepeatParser extends NodeParser {
    public RepeatParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "repeat"; }

    @Override public @NonNull String parse(@NonNull EvaluationContext context,
                                           @NonNull Map<String, Object> params) {
        val content = resolver.parseNested(NodeSupport.string(params.get("content"), ""), context);
        val count = Math.max(0, NodeSupport.integer(params.get("repeat")) == null
            ? 1 : NodeSupport.integer(params.get("repeat")));
        val separator = resolver.parseNested(NodeSupport.string(params.get("separator"), ""), context);
        return resolver.parseNested(NodeSupport.string(params.get("prefix"), ""), context)
            + String.join(separator, Collections.nCopies(count, content))
            + resolver.parseNested(NodeSupport.string(params.get("postfix"), ""), context);
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        if (args.isEmpty()) return null;
        int count = NodeSupport.integer(args, 1, 1);
        if (count <= 0) return "";
        return String.join(args.size() > 2 ? args.get(2) : "", Collections.nCopies(count, args.get(0)));
    }
}
