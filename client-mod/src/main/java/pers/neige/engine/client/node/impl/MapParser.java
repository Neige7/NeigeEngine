package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;

/** Reads values from action maps such as {@code <output::result>}. */
@Getter
public final class MapParser extends NodeParser {
    private final @NonNull String id;

    public MapParser(@NonNull NodeResolver resolver, @NonNull String id) {
        super(resolver);
        this.id = id;
    }

    @Override public @NonNull String getId() { return id; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        @Nullable Object value = context.global().get(id);
        if (params == null) return null;
        for (val key : params) {
            if (!(value instanceof Map<?, ?> map)) return null;
            value = map.get(key);
        }
        return value == null ? null : resolver.parseNested(String.valueOf(value), context);
    }
}
