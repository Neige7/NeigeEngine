package pers.neige.engine.client.node;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.evaluator.impl.JsEvaluator;
import pers.neige.engine.client.evaluator.impl.TypeSafeEvaluator;
import pers.neige.engine.common.variable.ClientNodeSpec;
import pers.neige.engine.common.variable.VariableTree;

final class ConfiguredNode extends NodeParser {
    private static final @NonNull ThreadLocal<Set<String>> ACTIVE = ThreadLocal.withInitial(HashSet::new);
    @Getter private final @NonNull String id;
    private final @NonNull VariableTree<Evaluator<String>> tree;

    ConfiguredNode(@NonNull NodeResolver resolver, @NonNull ScriptRuntime runtime, @NonNull String id,
                   @NonNull Map<String, Object> data) {
        super(resolver);
        this.id = id;
        tree = ClientNodeSpec.compile(id, data, value -> {
            val evaluator = EvaluatorFactory.create(runtime, String.class, value);
            if (evaluator instanceof TypeSafeEvaluator<?> safe && safe.getDelegate() instanceof JsEvaluator<?> js
                && js.getScript() == null) throw new IllegalArgumentException("Invalid client node expression");
            return evaluator;
        });
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context) {
        return parse(context, "");
    }

    @Override public @Nullable String parse(@NonNull EvaluationContext context, @Nullable String params) {
        val active = ACTIVE.get();
        if (active.size() >= 16 || !active.add(id)) {
            context.screen().recordClientEvent("client-node-cycle:" + id);
            return null;
        }
        try {
            val parsed = tree.parse(params == null ? "" : params);
            return parsed == null ? null : parsed.value().get(context.withArguments(parsed.args()));
        } finally {
            active.remove(id);
            if (active.isEmpty()) ACTIVE.remove();
        }
    }
}
