package pers.neige.engine.client.node.impl;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Collections;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class JoinParser extends NodeParser {
    public JoinParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "join"; }

    @Override public @NonNull String parse(@NonNull EvaluationContext context,
                                           @NonNull Map<String, Object> params) {
        var values = NodeSupport.strings(params.containsKey("values")
            ? params.get("values") : params.get("list"), context, resolver);
        val separator = resolver.parseNested(NodeSupport.string(params.get("separator"), ", "), context);
        val prefix = resolver.parseNested(NodeSupport.string(params.get("prefix"), ""), context);
        val postfix = resolver.parseNested(NodeSupport.string(params.get("postfix"), ""), context);
        var limit = NodeSupport.integer(params.get("limit")) == null
            ? -1 : NodeSupport.integer(params.get("limit"));
        @Nullable String truncated = params.get("truncated") == null ? null
            : resolver.parseNested(String.valueOf(params.get("truncated")), context);
        if (limit >= 0 && limit < values.size()) values = new ArrayList<>(values.subList(0, limit));
        else limit = -1;
        if ("true".equals(String.valueOf(params.get("shuffled")))) Collections.shuffle(values);
        val result = new StringBuilder(prefix).append(String.join(separator, values));
        if (limit >= 0 && truncated != null) result.append(separator).append(truncated);
        return result.append(postfix).toString();
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        if (args.isEmpty()) return null;
        return String.join(args.get(0), args.subList(1, args.size()));
    }
}
