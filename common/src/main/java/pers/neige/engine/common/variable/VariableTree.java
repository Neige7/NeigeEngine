package pers.neige.engine.common.variable;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.colonel.arguments.Argument;
import pers.neige.colonel.arguments.impl.BooleanArgument;
import pers.neige.colonel.arguments.impl.DoubleArgument;
import pers.neige.colonel.arguments.impl.FloatArgument;
import pers.neige.colonel.arguments.impl.IntegerArgument;
import pers.neige.colonel.arguments.impl.LongArgument;
import pers.neige.colonel.arguments.impl.StringArgument;
import pers.neige.colonel.context.NodeChain;
import pers.neige.colonel.node.Node;
import pers.neige.colonel.node.impl.LiteralNode;
import pers.neige.colonel.node.impl.RootNode;
import pers.neige.colonel.reader.StringReader;

/** Immutable after compilation. Each request has its own Colonel reader, context and arguments. */
public final class VariableTree<T> {
    public record Parsed<T>(@NonNull T value, @NonNull Map<String, Object> args) {}

    private final @NonNull RootNode<Void, T> root;
    private final @Nullable T fallback;

    public static <T> @NonNull VariableTree<T> compile(@NonNull String id, @NonNull Map<?, ?> config,
                                                      @NonNull Function<Object, T> compiler) {
        return new VariableTree<>(id, config, compiler);
    }

    private VariableTree(@NonNull String id, @NonNull Map<?, ?> config, @NonNull Function<Object, T> compiler) {
        root = new RootNode<>(id);
        fallback = config.containsKey("default-value") ? compiler.apply(config.get("default-value")) : null;
        build(root, config, compiler, Set.of("identifier", "params", "nextParam", "player"));
    }

    public @Nullable Parsed<T> parse(@NonNull String params) {
        val input = StringReader.of(params, '_', '\\');
        val context = root.parseExecuteContext(input, null);
        val value = context.execute(ignored -> fallback);
        if (value == null) return null;
        val args = new LinkedHashMap<String, Object>();
        args.put("identifier", root.getId());
        args.put("params", params);
        input.skipSeparator();
        args.put("nextParam", input.readString());
        for (val parsed : context.getNodeChain().getNodes()) {
            val key = parsed.getNode().getId();
            args.put(key, parsed.getArgument().getResult());
            args.put(key + "_success", parsed.getArgument().isSuccess());
        }
        return new Parsed<>(value, Collections.unmodifiableMap(args));
    }

    private void build(@NonNull Node<Void, T> node, @NonNull Map<?, ?> data, @NonNull Function<Object, T> compiler,
                       @NonNull Set<String> names) {
        if (data.containsKey("value")) {
            val value = compiler.apply(data.get("value"));
            node.setExecutor(ignored -> value);
        }
        if (data.containsKey("argument") && data.containsKey("literals")) {
            throw new IllegalArgumentException("argument 和 literals 不可并存");
        }
        if (data.containsKey("argument")) {
            val child = group(data.get("argument"));
            val key = key(child);
            val argument = argument(child);
            val fail = child.containsKey("fail-value") ? compiler.apply(child.get("fail-value")) : fallback;
            argument.setFailExecutor(ignored -> fail);
            build(node.thenArgument(key, argument), child, compiler, branch(names, key));
        } else if (data.containsKey("literals")) {
            if (!(data.get("literals") instanceof List<?> entries) || entries.isEmpty()) {
                throw new IllegalArgumentException("literals 需要非空列表");
            }
            val aliases = new HashSet<String>();
            for (val item : entries) {
                val child = group(item);
                val key = key(child);
                val labels = new ArrayList<String>();
                val raw = child.get("names");
                if (raw == null) labels.add(key);
                else if (raw instanceof List<?> list && !list.isEmpty()) {
                    for (val name : list) labels.add(text(name));
                } else throw new IllegalArgumentException("names 需要非空列表");
                for (val name : labels) {
                    if (!aliases.add(name.toLowerCase(Locale.ENGLISH))) throw new IllegalArgumentException("重复字面量 " + name);
                }
                val literal = LiteralNode.<Void, T>literal(key, labels);
                node.then(literal);
                build(literal, child, compiler, branch(names, key));
            }
        } else if (!data.containsKey("value") && (node != root || fallback == null)) {
            throw new IllegalArgumentException("末级节点缺少 value");
        }
    }

    private static @NonNull Set<String> branch(@NonNull Set<String> parent, @NonNull String key) {
        val names = new HashSet<>(parent);
        if (!names.add(key) || !names.add(key + "_success")) throw new IllegalArgumentException("参数名冲突 " + key);
        return names;
    }

    private @NonNull Argument<Void, ?, T> argument(@NonNull Map<?, ?> data) {
        val type = text(data.get("type"));
        Argument<Void, ?, T> result = switch (type) {
            case "string" -> new StringArgument<>(Integer.parseInt(option(data, "min-length", 1)),
                Integer.parseInt(option(data, "max-length", Integer.MAX_VALUE)), flag(data.get("read-all")));
            case "integer" -> new IntegerArgument<>(Integer.parseInt(option(data, "min", Integer.MIN_VALUE)),
                Integer.parseInt(option(data, "max", Integer.MAX_VALUE)));
            case "long" -> new LongArgument<>(Long.parseLong(option(data, "min", Long.MIN_VALUE)),
                Long.parseLong(option(data, "max", Long.MAX_VALUE)));
            case "float" -> new FloatArgument<>(Float.parseFloat(option(data, "min", -Float.MAX_VALUE)),
                Float.parseFloat(option(data, "max", Float.MAX_VALUE)));
            case "double" -> new DoubleArgument<>(Double.parseDouble(option(data, "min", -Double.MAX_VALUE)),
                Double.parseDouble(option(data, "max", Double.MAX_VALUE)));
            case "boolean" -> new BooleanArgument<>();
            default -> throw new IllegalArgumentException("未知变量参数类型 " + type);
        };
        boolean valid = true;
        if (result instanceof StringArgument<?, ?> arg) valid = arg.getMinLength() <= arg.getMaxLength();
        else if (result instanceof IntegerArgument<?, ?> arg) valid = arg.getMinimum() <= arg.getMaximum();
        else if (result instanceof LongArgument<?, ?> arg) valid = arg.getMinimum() <= arg.getMaximum();
        else if (result instanceof FloatArgument<?, ?> arg) valid = Float.isFinite(arg.getMinimum())
            && Float.isFinite(arg.getMaximum()) && arg.getMinimum() <= arg.getMaximum();
        else if (result instanceof DoubleArgument<?, ?> arg) valid = Double.isFinite(arg.getMinimum())
            && Double.isFinite(arg.getMaximum()) && arg.getMinimum() <= arg.getMaximum();
        if (!valid) throw new IllegalArgumentException("变量参数范围不合法 " + key(data));
        if (data.containsKey("default")) setDefault(result, String.valueOf(data.get("default")));
        return result;
    }

    private <A> void setDefault(@NonNull Argument<Void, A, T> argument, @NonNull String raw) {
        val value = argument.parse(new NodeChain<>(), StringReader.of(raw, '\0', '\0'), null);
        if (!value.isSuccess()) throw new IllegalArgumentException("变量参数默认值不合法");
        argument.setDefaultValue(value.getResult());
    }

    private static boolean flag(@Nullable Object raw) {
        if (raw == null || Boolean.FALSE.equals(raw) || "0".equals(raw.toString())) return false;
        if (Boolean.TRUE.equals(raw) || "1".equals(raw.toString())) return true;
        throw new IllegalArgumentException("read-all 需要布尔值");
    }

    private static @NonNull String option(@NonNull Map<?, ?> data, @NonNull String key, @NonNull Number fallback) {
        return data.containsKey(key) ? String.valueOf(data.get(key)) : fallback.toString();
    }

    private static @NonNull String key(@NonNull Map<?, ?> data) { return text(data.get("key")); }

    private static @NonNull String text(@Nullable Object raw) {
        if (raw instanceof String name && !name.isBlank()) return name;
        throw new IllegalArgumentException("变量节点需要非空字符串");
    }

    private static @NonNull Map<?, ?> group(@Nullable Object value) {
        if (value instanceof Map<?, ?> map) return map;
        throw new IllegalArgumentException("变量节点需要配置节");
    }
}
