package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ThreadLocalRandom;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

public class ChanceParser extends NodeParser {
    public ChanceParser(@NonNull NodeResolver resolver) { super(resolver); }
    @Override public @NonNull String getId() { return "chance"; }

    @Override public @NonNull String parse(@NonNull EvaluationContext context,
                                           @NonNull Map<String, Object> params) {
        return parse(context, List.of(NodeSupport.string(params.get("success"), ""),
            NodeSupport.string(params.get("total"), ""), NodeSupport.string(params.get("repeat"), ""),
            NodeSupport.string(params.get("min"), ""), NodeSupport.string(params.get("max"), "")));
    }

    @Override public @NonNull String parse(@NonNull EvaluationContext context, @NonNull List<String> args) {
        val success = NodeSupport.decimal(args, 0, 0);
        val total = NodeSupport.decimal(args, 1, 1);
        val repeat = NodeSupport.integer(args, 2, 1);
        var result = 0;
        for (int index = 0; index < Math.max(0, repeat); index++) {
            if (success > ThreadLocalRandom.current().nextDouble(0, total)) result++;
        }
        @Nullable Integer min = NodeSupport.integer(args, 3);
        @Nullable Integer max = NodeSupport.integer(args, 4);
        if (min != null) result = Math.max(result, min);
        if (max != null) result = Math.min(result, max);
        return Integer.toString(result);
    }
}
