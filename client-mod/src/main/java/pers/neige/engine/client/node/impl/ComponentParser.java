package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Reads a field from a component in the current GUI, including nested $ keys. */
public final class ComponentParser extends NodeParser {
    public ComponentParser(@NonNull NodeResolver resolver) {
        super(resolver);
    }

    @Override
    public @NonNull String getId() {
        return "component";
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull Map<String, Object> params) {
        val component = first(context, params, "component", "component-id", "id");
        val property = first(context, params, "property", "field", "key", "value");
        return context.screen().componentValue(component, property, null);
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        if (params.isEmpty()) return null;
        if (params.size() == 1 && !context.componentId().isEmpty()) {
            return context.screen().componentValue(context.componentId(), params.get(0), null);
        }
        val component = params.get(0);
        val property = params.size() < 2 ? "text" : params.get(1);
        val argument = params.size() < 3 ? null : String.join("_", params.subList(2, params.size()));
        return context.screen().componentValue(component, property, argument);
    }

    private @Nullable String first(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                   @NonNull String... keys) {
        for (val key : keys) {
            if (params.containsKey(key)) return getParsedValue(context, params, key);
        }
        return null;
    }
}
