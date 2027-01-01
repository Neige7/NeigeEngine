package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Reads the current Neige Engine GUI session. */
public final class GuiParser extends NodeParser {
    public GuiParser(@NonNull NodeResolver resolver) {
        super(resolver);
    }

    @Override
    public @NonNull String getId() {
        return "gui";
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull Map<String, Object> params) {
        val key = first(context, params, "key", "property", "field");
        val argument = first(context, params, "value", "argument", "id", "component");
        return read(context, key, argument);
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        val key = params.isEmpty() ? null : params.get(0);
        val argument = params.size() < 2 ? null : String.join("_", params.subList(1, params.size()));
        return read(context, key, argument);
    }

    private @Nullable String read(@NonNull EvaluationContext context, @Nullable String key, @Nullable String argument) {
        if (key == null || key.isBlank()) return null;
        if ("variable".equalsIgnoreCase(key) || "client-variable".equalsIgnoreCase(key)) {
            val literal = context.tooltipText(argument);
            if (literal != null) return literal;
        }
        val pointer = context.getPointer();
        if ("button".equals(key)) return pointer == null ? "" : pointer.getButton();
        if ("shift".equals(key)) return pointer == null ? "" : Boolean.toString(pointer.isShift());
        return context.screen().guiValue(key, argument);
    }

    private @Nullable String first(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                   @NonNull String... keys) {
        for (val key : keys) {
            if (params.containsKey(key)) return getParsedValue(context, params, key);
        }
        return null;
    }
}
