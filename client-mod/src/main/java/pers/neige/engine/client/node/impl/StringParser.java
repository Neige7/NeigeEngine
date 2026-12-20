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

public class StringParser extends NodeParser {
    public StringParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "string"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        val args = new ArrayList<String>();
        args.add(value(getParsedValue(context, params, "mode")));
        args.add(value(getParsedValue(context, params, "value")));
        for (String key : List.of("arg", "start", "end", "default", "target", "replacement")) {
            if (params.containsKey(key)) args.add(value(getParsedValue(context, params, key)));
        }
        return parse(context, args);
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        return NodeSupport.stringNode(args);
    }

    private static @NonNull String value(@Nullable String value) { return value == null ? "" : value; }
}
