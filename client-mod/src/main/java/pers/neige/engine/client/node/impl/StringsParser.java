package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;

public class StringsParser extends NodeParser {
    public StringsParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "strings"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return parse(context, NodeSupport.strings(params.get("values"), context, resolver));
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        return params.isEmpty() ? null : params.get(ThreadLocalRandom.current().nextInt(params.size()));
    }
}
