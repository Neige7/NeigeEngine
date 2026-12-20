package pers.neige.engine.client.node;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.evaluator.EvaluationContext;
import org.jetbrains.annotations.Nullable;

/**
 * One NeigeItems-style node parser. The resolver owns registration and dispatch;
 * each parser owns only the syntax and semantics of its node.
 */
@Getter
public abstract class NodeParser {
    protected final @NonNull NodeResolver resolver;

    public NodeParser(@NonNull NodeResolver resolver) {
        this.resolver = resolver;
    }

    public abstract @NonNull String getId();

    @Nullable
    public String parse(@NonNull EvaluationContext context, @NonNull Map<String, Object> params) {
        return parse(context);
    }

    @Nullable
    public String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        return parse(context);
    }

    @Nullable
    public String parse(@NonNull EvaluationContext context, @Nullable String params) {
        return parse(context, resolver.splitArgs(params));
    }

    @Nullable
    public String parse(@NonNull EvaluationContext context) {
        return null;
    }

    @Nullable
    protected String getParsedValue(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                    @NonNull String key) {
        val value = params.get(key);
        return value == null ? null : resolver.parseNested(String.valueOf(value), context);
    }

    @Nullable
    protected <T> T parse(@Nullable String input, @Nullable T fallback, @NonNull Function<String, T> parser,
                          @NonNull String errorMessage) {
        if (input == null || input.isEmpty()) return fallback;
        T result = parser.apply(input);
        if (result != null) return result;
        warning(errorMessage.replace("{0}", input));
        return null;
    }

    protected void warning(@NonNull String message) {
        resolver.warning(getId(), message);
    }

    @Nullable
    protected String unsupported(@NonNull EvaluationContext context) {
        context.screen().recordClientEvent("client-node-unsupported:" + getId());
        return null;
    }
}
