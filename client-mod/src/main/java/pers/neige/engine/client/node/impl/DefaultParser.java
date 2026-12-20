package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class DefaultParser extends NodeParser {
    public DefaultParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "default"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return handle(context, getParsedValue(context, params, "key"),
            getParsedValue(context, params, "default"));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        return handle(context, args.isEmpty() ? null : args.get(0),
            args.size() > 1 ? args.get(1) : null);
    }

    private @Nullable String handle(@NonNull EvaluationContext context, @Nullable String key,
                                    @Nullable String def) {
        if (key == null) return def;
        resolver.parseNodeSpec(key, context);
        val value = context.sectionCache().containsKey(key)
            ? context.sectionCache().get(key) : def;
        return value == null ? null : String.valueOf(value);
    }
}
