package pers.neige.engine.client.node.impl;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;

@Getter
abstract class ComponentValueParser extends NodeParser {
    private final @NonNull String id;
    private final @NonNull String key;

    ComponentValueParser(@NonNull NodeResolver resolver, @NonNull String id, @NonNull String key) {
        super(resolver);
        this.id = id;
        this.key = key;
    }

    @Override public final @NonNull String getId() { return id; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        return parse(context);
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context) {
        val value = context.screen().componentValue(context.componentId(), key);
        return value == null ? null : String.valueOf(value);
    }
}
