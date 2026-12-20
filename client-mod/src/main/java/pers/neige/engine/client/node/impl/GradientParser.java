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

public class GradientParser extends NodeParser {
    public GradientParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "gradient"; }

    @Override public @Nullable String parse(@NonNull EvaluationContext context,
                                            @NonNull Map<String, Object> params) {
        val values = new ArrayList<String>();
        values.add(value(params.containsKey("colorStart") ? getParsedValue(context, params, "colorStart")
            : getParsedValue(context, params, "color-start")));
        values.add(value(params.containsKey("colorEnd") ? getParsedValue(context, params, "colorEnd")
            : getParsedValue(context, params, "color-end")));
        values.add(value(getParsedValue(context, params, "step")));
        values.add(value(getParsedValue(context, params, "text")));
        return parse(context, values);
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        if (args.size() < 4) return null;
        val start = NodeSupport.color(args.get(0));
        val end = NodeSupport.color(args.get(1));
        val step = Math.max(1, NodeSupport.integer(args, 2, 1));
        val text = args.get(3);
        if (text.length() <= step) return NodeSupport.hex(start) + text;
        val result = new StringBuilder();
        val length = Math.max(1, text.length() - 1);
        var current = 1;
        for (int index = 0; index < text.length(); index++) {
            if (current == 1) result.append(NodeSupport.hex(
                NodeSupport.interpolate(start, end, (double) index / length)));
            result.append(text.charAt(index));
            current = current == step ? 1 : current + 1;
        }
        return result.toString();
    }

    private static @NonNull String value(@Nullable String value) {
        return value == null ? "" : value;
    }
}
