package pers.neige.engine.client.node.impl;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;

@Getter
abstract class UnsupportedParser extends NodeParser {
    private final @NonNull String id;

    UnsupportedParser(@NonNull NodeResolver resolver, @NonNull String id) {
        super(resolver);
        this.id = id;
    }

    @Override public final @NonNull String getId() { return id; }
    @Override public @Nullable String parse(@NonNull EvaluationContext context) { return unsupported(context); }
    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return unsupported(context);
    }
}
