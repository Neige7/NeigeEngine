package pers.neige.engine.client.action;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.CompletionStage;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.Executor;
import java.util.concurrent.ForkJoinPool;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.BiFunction;
import java.util.logging.Level;
import java.util.logging.Logger;
import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.gui.sound.ClientUiSound;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.action.impl.*;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import org.jetbrains.annotations.Nullable;

/**
 * Recursive client Action compiler and executor.
 *
 * <p>This intentionally mirrors NI's action factory instead of treating client actions as
 * a string-only convenience feature.  The client layer has one execution thread, so the
 * server's sync/async distinction becomes deterministic serial ordering here; it does not
 * change the structure or stop/result semantics of the action tree.</p>
 */
public final class ActionManager {
    private static final @NonNull Logger LOGGER = Logger.getLogger("NeigeEngine");
    @Getter
    private final @NonNull ScriptRuntime runtime;
    @Getter
    private final @NonNull NodeResolver nodes;
    private static final @NonNull Executor ASYNC_EXECUTOR = ForkJoinPool.commonPool();
    private final @NonNull Map<String, Handler> handlers = new LinkedHashMap<>();
    private final @NonNull Action nullAction;

    public ActionManager() {
        try { runtime = new ScriptRuntime(); }
        catch (Exception error) { throw new IllegalStateException("Unable to initialize the bundled Nashorn engine", error); }
        nodes = new NodeResolver();
        nullAction = new NullAction(this);
        registerHandlers();
    }

    @NonNull
    public ScriptRuntime runtime() { return runtime; }

    @NonNull
    public NodeResolver nodes() { return nodes; }

    @NonNull
    public Action compile(@Nullable Object source) {
        if (source == null) return nullAction;
        if (source instanceof Action action) return action;
        if (source instanceof String string) return compileString(string);
        if (source instanceof Iterable<?> iterable) {
            val values = new ArrayList<Object>(); for (val value : iterable) values.add(value);
            return new ListAction(this, values);
        }
        val config = ActionConfig.map(EvaluatorFactory.javaValue(source));
        if (config == null) return nullAction;
        val type = ActionConfig.string(config, "type", "").toLowerCase(Locale.ROOT);
        switch (type) {
            case "condition" -> { return new ConditionAction(this, config); }
            case "condition-weight", "condition_weight" -> { return new ConditionWeightAction(this, config); }
            case "contains" -> { return new ContainsAction(this, config); }
            case "double-tree", "double_tree" -> { return new DoubleTreeAction(this, config); }
            case "int-tree", "int_tree", "integer-tree", "integer_tree" -> { return new IntTreeAction(this, config); }
            case "key" -> { return new KeyAction(this, config); }
            case "label" -> { return new LabelAction(this, config); }
            case "weight" -> { return new WeightAction(this, config); }
            case "while" -> { return new WhileAction(this, config); }
            case "repeat" -> { return new RepeatAction(this, config); }
            case "post" -> { return new PostAction(this, config); }
            case "translate", "move", "set-translation", "scale", "set-scale",
                "rotate", "set-rotation", "alpha", "set-alpha", "reset-transform" -> {
                return new ComponentTransformAction(this, config, type);
            }
            case "list" -> { return compile(config.get("actions")); }
            case "raw", "raw-string" -> { return new RawStringAction(this,
                ActionConfig.string(config, "action", ""), ActionConfig.string(config, "key", ""),
                ActionConfig.string(config, "content", "")); }
            case "string" -> { return new StringAction(this,
                ActionConfig.string(config, "action", ""), ActionConfig.string(config, "key", ""),
                ActionConfig.string(config, "content", "")); }
            default -> { }
        }
        if (config.containsKey("condition")) return new ConditionAction(this, config);
        if (config.containsKey("repeat")) return new RepeatAction(this, config);
        if (config.containsKey("while")) return new WhileAction(this, config);
        if (config.containsKey("label")) return new LabelAction(this, config);
        if (config.size() == 1) {
            val entry = config.entrySet().iterator().next();
            if ("actions".equalsIgnoreCase(entry.getKey())) return compile(entry.getValue());
            if (entry.getValue() instanceof String string) return compileString(entry.getKey() + ": " + string);
        }
        return nullAction;
    }

    @NonNull
    public List<Action> compile(@NonNull List<String> sources) {
        val actions = new ArrayList<Action>();
        for (val source : sources) if (source != null && !source.isBlank()) actions.add(compile(source));
        return actions;
    }

    @NonNull
    public List<Action> compileObjects(@NonNull List<?> sources) {
        val actions = new ArrayList<Action>();
        for (val source : sources) if (source != null) actions.add(compile(source));
        return actions;
    }

    @NonNull
    public CompletableFuture<ActionResult> execute(@NonNull List<Action> actions, @NonNull ClientGuiSession screen,
                                                   @Nullable String componentId, @Nullable String actionId,
                                                   @Nullable String value) {
        return execute(actions, new ActionContext(screen, componentId, actionId, value));
    }

    @NonNull
    public CompletableFuture<ActionResult> execute(@NonNull List<Action> actions, @NonNull ActionContext context) {
        var result = CompletableFuture.completedFuture(ActionResult.SUCCESS);
        for (Action action : actions) {
            result = result.thenCompose(previous -> previous.isStop()
                ? CompletableFuture.completedFuture(previous)
                : action.evalAsyncSafe(context));
        }
        return result;
    }

    @NonNull
    CompletableFuture<ActionResult> evalAsyncSafe(@NonNull Action action, @NonNull ActionContext context) {
        if (context.cancelled()) return CompletableFuture.completedFuture(ActionResult.STOP);
        boolean clientThread = isClientThread();
        boolean requiresClientThread = context.isSync() || !action.canRunInOtherThread();
        if (requiresClientThread && !clientThread) {
            return scheduleOnClientThread(action, context);
        }
        if (!requiresClientThread && clientThread) {
            return CompletableFuture.supplyAsync(() -> invoke(action, context), ASYNC_EXECUTOR)
                .thenCompose(value -> value);
        }
        return invoke(action, context);
    }

    @NonNull
    private CompletableFuture<ActionResult> scheduleOnClientThread(@NonNull Action action,
                                                                    @NonNull ActionContext context) {
        val result = new CompletableFuture<ActionResult>();
        try {
            Minecraft.getInstance().execute(() -> invoke(action, context).whenComplete((value, error) -> {
                if (error == null) result.complete(value);
                else result.completeExceptionally(error);
            }));
        } catch (Throwable error) {
            result.completeExceptionally(error);
        }
        return result;
    }

    @NonNull
    private CompletableFuture<ActionResult> invoke(@NonNull Action action, @NonNull ActionContext context) {
        if (context.cancelled()) return CompletableFuture.completedFuture(ActionResult.STOP);
        try {
            val result = action.evalAction(context);
            if (result == null) return CompletableFuture.failedFuture(
                new IllegalStateException("Action returned a null future"));
            return result.whenComplete((value, error) -> {
                if (error != null) recordError(context, error);
            });
        } catch (Throwable error) {
            recordError(context, error);
            return CompletableFuture.failedFuture(error);
        }
    }

    @NonNull
    public CompletableFuture<ActionResult> runHandler(@NonNull String key, @NonNull ActionContext context,
                                                      @NonNull String content) {
        Handler handler = handlers.get(key.toLowerCase(Locale.ROOT));
        if (handler == null) {
            context.screen().recordClientEvent("client-action-unsupported:" + key);
            return CompletableFuture.completedFuture(ActionResult.STOP);
        }
        try { return handler.function().apply(context, content); }
        catch (Throwable error) { recordError(context, error); return CompletableFuture.failedFuture(error); }
    }

    @NonNull
    public CompletableFuture<ActionResult> actionResult(@Nullable Object value) {
        if (value instanceof CompletionStage<?> stage) {
            return stage.toCompletableFuture().thenApply(ActionResult::from);
        }
        return CompletableFuture.completedFuture(ActionResult.from(value));
    }

    @NonNull
    public EvaluationContext evaluation(@NonNull ActionContext context) {
        return new EvaluationContext(context.screen(), context.componentId(), context.actionId(), context.value());
    }

    @Nullable
    public String parseNode(@Nullable String text, @NonNull ActionContext context) {
        return nodes.parseValue(text, evaluation(context));
    }

    public void registerNode(@NonNull NodeParser parser) {
        nodes.register(parser);
    }

    @Nullable
    public CompiledScript compileCondition(@Nullable Object source) {
        return source == null ? null : compileScript(String.valueOf(source));
    }

    public boolean condition(@Nullable CompiledScript script, @NonNull ActionContext context) {
        if (script == null) return true;
        try {
            val value = script.eval(context.bindings());
            return value instanceof Boolean booleanValue ? booleanValue : Boolean.parseBoolean(String.valueOf(value));
        } catch (Throwable error) { return false; }
    }

    @NonNull
    public CompletableFuture<ActionResult> executeWeighted(@NonNull List<WeightedAction> source, double totalWeight,
                                                           int amount, boolean ordered, @NonNull ActionContext context) {
        if (source.isEmpty() || totalWeight <= 0 || amount <= 0) {
            return CompletableFuture.completedFuture(ActionResult.SUCCESS);
        }
        if (amount >= source.size()) return executeAll(source, context);
        val remaining = new ArrayList<WeightedAction>(source);
        val selected = new ArrayList<WeightedAction>();
        int count = Math.min(amount, remaining.size());
        for (int index = 0; index < count; index++) {
            double total = remaining.stream().mapToDouble(WeightedAction::weight).sum();
            double random = ThreadLocalRandom.current().nextDouble(total);
            int selectedIndex = remaining.size() - 1;
            for (int candidate = 0; candidate < remaining.size(); candidate++) {
                random -= remaining.get(candidate).weight();
                if (random <= 0) { selectedIndex = candidate; break; }
            }
            selected.add(remaining.remove(selectedIndex));
        }
        if (ordered) selected.sort(Comparator.comparingInt(WeightedAction::index));
        return executeAll(selected, context);
    }

    @NonNull
    private CompletableFuture<ActionResult> executeAll(@NonNull List<WeightedAction> actions,
                                                       @NonNull ActionContext context) {
        var result = CompletableFuture.completedFuture(ActionResult.SUCCESS);
        for (WeightedAction weighted : actions) {
            result = result.thenCompose(previous -> previous.isStop()
                ? CompletableFuture.completedFuture(previous)
                : weighted.action().evalAsyncSafe(context));
        }
        return result;
    }

    @NonNull
    private Action compileString(@NonNull String source) {
        val split = source.split(": ", 2);
        val key = split[0].trim().toLowerCase(Locale.ROOT);
        val content = split.length > 1 ? split[1] : "";
        if ("js".equals(key)) {
            try { return new JsAction(this, content); }
            catch (Throwable error) {
                return new JavaAction(this, (manager, context) -> {
                    recordError(context, error); return CompletableFuture.completedFuture(ActionResult.STOP);
                });
            }
        }
        return new StringAction(this, source, key, content);
    }

    @Nullable
    private CompiledScript compileScript(@NonNull String source) {
        try { return runtime.compile(source); }
        catch (Exception error) { return null; }
    }

    private void recordError(@NonNull ActionContext context, @NonNull Throwable error) {
        if (context.cancelled()) return;
        Throwable cause = error;
        while (cause.getCause() != null && (cause instanceof java.util.concurrent.CompletionException
            || cause instanceof java.util.concurrent.ExecutionException)) cause = cause.getCause();
        if (cause instanceof java.util.concurrent.CancellationException) return;
        context.screen().recordClientEvent("client-action-error:" + context.componentId() + ":"
            + context.actionId() + ":" + cause.getClass().getSimpleName());
        if (context.getScope() != null) context.getScope().fail(cause);
        else LOGGER.log(Level.WARNING, "Client GUI action failed: " + context.actionId(), error);
    }

    public void register(@Nullable String id, boolean asyncSafe,
                         @Nullable BiFunction<ActionContext, String, CompletableFuture<ActionResult>> handler) {
        if (id != null && handler != null) handlers.put(id.toLowerCase(Locale.ROOT), new Handler(handler, asyncSafe));
    }

    public void register(@Nullable String id, @Nullable BiFunction<ActionContext, String, ActionResult> handler) {
        if (id == null || handler == null) return;
        register(id, true, (context, content) -> CompletableFuture.completedFuture(handler.apply(context, content)));
    }

    public void registerSync(@Nullable String id, @Nullable BiFunction<ActionContext, String, ActionResult> handler) {
        if (id == null || handler == null) return;
        register(id, false, (context, content) -> CompletableFuture.completedFuture(handler.apply(context, content)));
    }

    public boolean handlerAsyncSafe(@NonNull String id) {
        Handler handler = handlers.get(id.toLowerCase(Locale.ROOT));
        return handler == null || handler.asyncSafe();
    }

    private static boolean isClientThread() {
        try { return Minecraft.getInstance().isSameThread(); }
        catch (Throwable ignored) { return true; }
    }

    private record Handler(@NonNull BiFunction<ActionContext, String, CompletableFuture<ActionResult>> function,
                           boolean asyncSafe) { }

    private void registerHandlers() {
        registerSync("client-set-variable", (context, content) -> {
            int split = content.indexOf(' '); if (split < 1) return ActionResult.STOP;
            context.client().setVariable(content.substring(0, split), content.substring(split + 1)); return ActionResult.SUCCESS;
        });
        registerSync("client-set-global", (context, content) -> setGlobal(context, content, ValueKind.STRING));
        registerSync("client-set-global-int", (context, content) -> setGlobal(context, content, ValueKind.INTEGER));
        registerSync("client-set-global-long", (context, content) -> setGlobal(context, content, ValueKind.LONG));
        registerSync("client-set-global-double", (context, content) -> setGlobal(context, content, ValueKind.DOUBLE));
        registerSync("set-global", (context, content) -> setGlobal(context, content, ValueKind.STRING));
        registerSync("set-global-int", (context, content) -> setGlobal(context, content, ValueKind.INTEGER));
        registerSync("set-global-long", (context, content) -> setGlobal(context, content, ValueKind.LONG));
        registerSync("set-global-double", (context, content) -> setGlobal(context, content, ValueKind.DOUBLE));
        registerSync("client-del-global", (context, content) -> { context.global().remove(content); return ActionResult.SUCCESS; });
        registerSync("del-global", (context, content) -> { context.global().remove(content); return ActionResult.SUCCESS; });
        registerSync("client-toggle", (context, content) -> toggle(context, content));
        registerSync("client-show", (context, content) -> visible(context, content, true));
        registerSync("client-hide", (context, content) -> visible(context, content, false));
        registerSync("client-set-input", (context, content) -> {
            val split = content.indexOf(' ');
            val id = split < 0 ? content : content.substring(0, split);
            val value = split < 0 ? "" : content.substring(split + 1);
            return context.client().setInput(id, value) ? ActionResult.SUCCESS : ActionResult.STOP;
        });
        registerSync("client-set-checked", (context, content) -> {
            int split = content.indexOf(' '); if (split < 1) return ActionResult.STOP;
            context.client().setChecked(content.substring(0, split), Boolean.parseBoolean(content.substring(split + 1).trim()));
            return ActionResult.SUCCESS;
        });
        registerSync("client-translate", (context, content) -> transform(context, content, TransformKind.TRANSLATE));
        registerSync("client-move", (context, content) -> transform(context, content, TransformKind.TRANSLATE));
        registerSync("client-scale", (context, content) -> transform(context, content, TransformKind.SCALE));
        registerSync("client-rotate", (context, content) -> transform(context, content, TransformKind.ROTATE));
        registerSync("client-alpha", (context, content) -> transform(context, content, TransformKind.ALPHA));
        registerSync("client-reset-transform", (context, content) -> {
            if (content.isBlank()) return ActionResult.STOP;
            context.client().resetTransform(content.trim());
            return ActionResult.SUCCESS;
        });
        registerSync("client-sound", (context, content) -> {
            String resolved = parseNode(content, context);
            ClientUiSound.playFromArgs(resolved == null ? content : resolved);
            return ActionResult.SUCCESS;
        });
        registerSync("client-close", (context, content) -> { context.client().close(); return ActionResult.SUCCESS; });
        registerSync("close", (context, content) -> { context.client().close(); return ActionResult.SUCCESS; });
        registerSync("client-record", (context, content) -> { context.client().record(content); return ActionResult.SUCCESS; });
        register("return", (context, content) -> content.isEmpty() ? ActionResult.STOP : ActionResult.stop(content));
        register("return-weight", (context, content) -> {
            String[] args = content.split(" ", 2);
            int priority = ActionConfig.integer(args.length == 0 ? null : args[0], 1);
            return ActionResult.stop(args.length > 1 ? args[1] : null, priority);
        });
        registerSync("sync", (context, content) -> {
            context.setSync(true);
            return ActionResult.SUCCESS;
        });
        register("async", (context, content) -> {
            context.setSync(false);
            return ActionResult.SUCCESS;
        });
        register("delay", true, (context, content) -> {
            long ticks = Math.max(0L, parseLong(parseNode(content, context)));
            context.screen().recordClientEvent("client-delay:" + ticks);
            if (context.getScope() != null) return context.getScope().delay(ticks);
            return CompletableFuture.supplyAsync(
                () -> ActionResult.SUCCESS,
                CompletableFuture.delayedExecutor(ticks * 50L, java.util.concurrent.TimeUnit.MILLISECONDS)
            );
        });
    }

    private enum ValueKind { STRING, INTEGER, LONG, DOUBLE }

    private static ActionResult setGlobal(@NonNull ActionContext context, @NonNull String content,
                                          @NonNull ValueKind kind) {
        int split = content.indexOf(' '); if (split < 1) return ActionResult.STOP;
        val key = content.substring(0, split);
        val value = content.substring(split + 1);
        val parsed = switch (kind) {
            case STRING -> value;
            case INTEGER -> ActionConfig.integer(value, 0);
            case LONG -> parseLong(value);
            case DOUBLE -> ActionConfig.decimal(value, 0);
        };
        context.global().put(key, parsed); return ActionResult.SUCCESS;
    }

    @NonNull
    private static Long parseLong(@NonNull String value) {
        try { return Long.parseLong(value); } catch (NumberFormatException ignored) { return 0L; }
    }

    private static ActionResult toggle(@NonNull ActionContext context, @NonNull String content) {
        if (content.isBlank()) return ActionResult.STOP;
        return visible(context, content, !context.client().isVisible(content.trim()));
    }

    private static ActionResult visible(@NonNull ActionContext context, @NonNull String content, boolean visible) {
        if (content.isBlank()) return ActionResult.STOP;
        context.client().setVisible(content.trim(), visible); return ActionResult.SUCCESS;
    }

    private static ActionResult transform(@NonNull ActionContext context, @NonNull String content,
                                          @NonNull TransformKind kind) {
        val args = content.trim().split("\\s+");
        if (args.length < 2) return ActionResult.STOP;
        try {
            return switch (kind) {
                case TRANSLATE -> {
                    if (args.length < 3) yield ActionResult.STOP;
                    context.client().setTranslation(args[0], Float.parseFloat(args[1]), Float.parseFloat(args[2]));
                    yield ActionResult.SUCCESS;
                }
                case SCALE -> {
                    float x = Float.parseFloat(args[1]);
                    float y = args.length > 2 ? Float.parseFloat(args[2]) : x;
                    context.client().setScale(args[0], x, y);
                    yield ActionResult.SUCCESS;
                }
                case ROTATE -> {
                    context.client().setRotation(args[0], Float.parseFloat(args[1]));
                    yield ActionResult.SUCCESS;
                }
                case ALPHA -> {
                    context.client().setAlpha(args[0], Float.parseFloat(args[1]));
                    yield ActionResult.SUCCESS;
                }
            };
        } catch (NumberFormatException error) {
            return ActionResult.STOP;
        }
    }

    private enum TransformKind { TRANSLATE, SCALE, ROTATE, ALPHA }
}
