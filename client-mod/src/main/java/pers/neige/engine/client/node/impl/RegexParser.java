package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class RegexParser extends NodeParser {
    public RegexParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "regex"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return NodeSupport.regex(
            NodeSupport.string(params.get("mode"), ""),
            resolver.parseNested(NodeSupport.string(params.get("value"), ""), context),
            resolver.parseNested(NodeSupport.string(params.get("pattern"), ""), context),
            NodeSupport.string(params.get("group"), null), NodeSupport.string(params.get("default"), null),
            NodeSupport.string(params.get("replacement"), null), NodeSupport.string(params.get("flags"), null),
            NodeSupport.string(params.get("literal-replacement"), null));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        if (args.size() < 3) return null;
        return NodeSupport.regex(args.get(0), args.get(1), args.get(2),
            value(args, 3), value(args, 4), value(args, 5), value(args, 6), value(args, 7));
    }

    private static @Nullable String value(@NonNull List<String> values, int index) {
        return index < values.size() ? values.get(index) : null;
    }
}
