package pers.neige.engine.client.node;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.variable.ClientNodeSpec;
import pers.neige.engine.client.node.impl.AmountParser;
import pers.neige.engine.client.node.impl.CalcParser;
import pers.neige.engine.client.node.impl.CalculationParser;
import pers.neige.engine.client.node.impl.ChanceParser;
import pers.neige.engine.client.node.impl.CheckParser;
import pers.neige.engine.client.node.impl.DamageParser;
import pers.neige.engine.client.node.impl.DataParser;
import pers.neige.engine.client.node.impl.DefaultParser;
import pers.neige.engine.client.node.impl.FastCalcParser;
import pers.neige.engine.client.node.impl.FormatParser;
import pers.neige.engine.client.node.impl.GaussianParser;
import pers.neige.engine.client.node.impl.GuiParser;
import pers.neige.engine.client.node.impl.GradientParser;
import pers.neige.engine.client.node.impl.InheritParser;
import pers.neige.engine.client.node.impl.ItemIdParser;
import pers.neige.engine.client.node.impl.JavascriptParser;
import pers.neige.engine.client.node.impl.JoinParser;
import pers.neige.engine.client.node.impl.LoreParser;
import pers.neige.engine.client.node.impl.LoreSizeParser;
import pers.neige.engine.client.node.impl.MapParser;
import pers.neige.engine.client.node.impl.NameParser;
import pers.neige.engine.client.node.impl.NbtParser;
import pers.neige.engine.client.node.impl.NumberParser;
import pers.neige.engine.client.node.impl.OriginalScreenParser;
import pers.neige.engine.client.node.impl.PapiParser;
import pers.neige.engine.client.node.impl.PlayerParser;
import pers.neige.engine.client.node.impl.ComponentParser;
import pers.neige.engine.client.node.impl.RegexParser;
import pers.neige.engine.client.node.impl.RepeatParser;
import pers.neige.engine.client.node.impl.StringParser;
import pers.neige.engine.client.node.impl.StringsParser;
import pers.neige.engine.client.node.impl.TypeParser;
import pers.neige.engine.client.node.impl.VarParser;
import pers.neige.engine.client.node.impl.WeightParser;
import pers.neige.engine.client.node.impl.WhenParser;
import pers.neige.engine.client.node.impl.WholeLoreParser;
import org.jetbrains.annotations.Nullable;

/**
 * NeigeItems-style node registry and parser dispatcher.
 *
 * <p>Parsing is deliberately separate from node implementations: this class only
 * handles private sections, immediate node syntax, recursion, caching and registry
 * lookup. The individual node semantics live in {@code node.impl}.</p>
 */
public final class NodeResolver {
    private static final @NonNull NodeResolver DEFAULT = new NodeResolver();
    private static volatile long configuredRevision;

    @Getter(AccessLevel.PACKAGE)
    private final @NonNull Map<String, NodeParser> parsers = new LinkedHashMap<>();
    private volatile @NonNull Map<String, NodeParser> configured = Map.of();

    public NodeResolver() {
        register(new AmountParser(this));
        register(new CalculationParser(this));
        register(new ChanceParser(this));
        register(new CheckParser(this));
        register(new DamageParser(this));
        register(new DataParser(this));
        register(new DefaultParser(this));
        register(new FastCalcParser(this));
        register(new FormatParser(this));
        register(new GaussianParser(this));
        register(new GuiParser(this));
        register(new GradientParser(this));
        register(new InheritParser(this));
        register(new ItemIdParser(this));
        register(new JavascriptParser(this));
        register(new JoinParser(this));
        register(new LoreParser(this));
        register(new LoreSizeParser(this));
        register(new MapParser(this, "input"));
        register(new MapParser(this, "output"));
        register(new NameParser(this));
        register(new NbtParser(this));
        register(new NumberParser(this));
        register(new OriginalScreenParser(this));
        register(new PapiParser(this));
        register(new PlayerParser(this));
        register(new ComponentParser(this));
        register(new RegexParser(this));
        register(new RepeatParser(this));
        register(new StringParser(this));
        register(new StringsParser(this));
        register(new TypeParser(this));
        register(new VarParser(this));
        register(new WeightParser(this));
        register(new WhenParser(this));
        register(new WholeLoreParser(this));
        register(new CalcParser(this));
        registerAlias("string-list", "strings");
        registerAlias("screen", "gui");
        registerAlias("original", "original-screen");
        registerAlias("vanilla-screen", "original-screen");
        registerAlias("gui-info", "gui");
        registerAlias("player-info", "player");
        registerAlias("client-player", "player");
        registerAlias("gui-component", "component");
    }

    public void register(@Nullable NodeParser parser) {
        if (parser != null) parsers.put(parser.getId().toLowerCase(Locale.ROOT), parser);
    }

    public void registerAlias(@Nullable String alias, @NonNull String target) {
        NodeParser parser = parsers.get(target.toLowerCase(Locale.ROOT));
        if (parser != null && alias != null && !alias.isBlank()) {
            parsers.put(alias.toLowerCase(Locale.ROOT), parser);
        }
    }

    @Nullable
    public NodeParser getNodeParser(@Nullable String id) {
        if (id == null) return null;
        val key = id.toLowerCase(Locale.ROOT);
        val parser = parsers.get(key);
        return parser == null ? configured.get(key) : parser;
    }

    /** Publish a single immutable snapshot to both the Action and Evaluator entry points. */
    public void loadConfigured(@Nullable NbtCompound definitions, @NonNull ScriptRuntime runtime) {
        clearConfigured();
        if (definitions == null) return;
        if (definitions.values().size() > ClientNodeSpec.LIMIT) throw new IllegalArgumentException("Too many nodes");
        val next = new LinkedHashMap<String, NodeParser>();
        for (val id : definitions.values().keySet()) {
            val data = definitions.getCompound(id);
            if (data == null || parsers.containsKey(id) || DEFAULT.parsers.containsKey(id)) {
                throw new IllegalArgumentException("Invalid client node");
            }
            if (data.getBoolean("enabled", true)) next.put(id, new ConfiguredNode(this, runtime, id, data.toJava()));
        }
        if (!next.isEmpty()) {
            configured = DEFAULT.configured = Map.copyOf(next);
            configuredRevision++;
        }
    }

    public void clearConfigured() {
        if (configured.isEmpty() && DEFAULT.configured.isEmpty()) return;
        configured = DEFAULT.configured = Map.of();
        configuredRevision++;
    }

    public static long configuredRevision() {
        return configuredRevision;
    }

    public int configuredCount() {
        return configured.size();
    }

    @Nullable
    public static String parse(@Nullable String input, @NonNull EvaluationContext context) {
        return DEFAULT.parseValue(input, context);
    }

    /** Compatibility facade for the first client Node API. */
    @Nullable
    public String parseNode(@Nullable String input, @NonNull EvaluationContext context) {
        return parseValue(input, context);
    }

    @Nullable
    public String parseValue(@Nullable String input, @NonNull EvaluationContext context) {
        return parseValue(input, context, 0);
    }

    @Nullable
    public String parseNested(@Nullable String input, @NonNull EvaluationContext context) {
        return parseValue(input, context, 0);
    }

    @NonNull
    public List<String> splitArgs(@Nullable String input) {
        val result = new ArrayList<String>();
        val current = new StringBuilder();
        boolean escaped = false;
        for (char value : input == null ? new char[0] : input.toCharArray()) {
            if (value == '_' && !escaped) {
                result.add(current.toString());
                current.setLength(0);
            } else {
                if (escaped && value != '_') current.append('\\');
                if (value != '\\' || escaped) current.append(value);
            }
            escaped = value == '\\' && !escaped;
        }
        result.add(current.toString());
        return result;
    }

    public void warning(@NonNull String parser, @NonNull String message) {
        // Client nodes have no Bukkit logger; the structured event is observable in tests.
        // The parser still reports the same failure boundary as NI's warning path.
    }

    @Nullable
    private String parseValue(@Nullable String input, @NonNull EvaluationContext context, int depth) {
        if (input == null || depth > 16) return input;
        return parseNodes(input, context, depth);
    }

    private record Pending(StringBuilder text, int itemReads) {}

    @NonNull
    private String parseNodes(@NonNull String input, @NonNull EvaluationContext context, int depth) {
        val nodes = new ArrayDeque<Pending>();
        val result = new StringBuilder();
        boolean escaped = false;
        for (char current : input.toCharArray()) {
            if (current == '<' && !escaped) {
                nodes.addLast(new Pending(new StringBuilder(), context.itemTextReads()));
            } else if (current == '>' && !escaped) {
                if (nodes.isEmpty()) result.append(current);
                else {
                    val node = nodes.removeLast();
                    val raw = node.text().toString();
                    // Output from an item is text, never a parser name, template or script argument.
                    var parsed = node.itemReads() == context.itemTextReads()
                        ? parseNodeSpec(raw, context, depth + 1) : "";
                    if (parsed == null) parsed = "<" + raw + ">";
                    val parent = nodes.peekLast();
                    if (parent == null) result.append(parsed); else parent.text().append(parsed);
                }
            } else {
                StringBuilder target = nodes.isEmpty() ? result : nodes.peekLast().text();
                if (escaped && current != '<' && current != '>' && current != '\\') target.append('\\');
                if (current != '\\' || escaped) target.append(current);
            }
            escaped = current == '\\' && !escaped;
        }
        while (!nodes.isEmpty()) result.append('<').append(nodes.removeFirst().text());
        return result.toString();
    }

    @Nullable
    public String parseNodeSpec(@NonNull String spec, @NonNull EvaluationContext context) {
        return parseNodeSpec(spec, context, 0);
    }

    @Nullable
    private String parseNodeSpec(@NonNull String spec, @NonNull EvaluationContext context, int depth) {
        int separator = spec.indexOf("::");
        if (separator < 0) return parsePrivate(spec, context, depth);
        String id = spec.substring(0, separator).trim().toLowerCase(Locale.ROOT);
        NodeParser parser = getNodeParser(id);
        if (parser == null) return null;
        try {
            String params = spec.substring(separator + 2);
            return params.isEmpty() ? parser.parse(context) : parser.parse(context, params);
        } catch (Throwable error) {
            context.screen().recordClientEvent("client-node-error:" + id);
            return null;
        }
    }

    @Nullable
    private String parsePrivate(@NonNull String key, @NonNull EvaluationContext context, int depth) {
        val cache = context.sectionCache();
        if (cache.containsKey(key)) {
            val cached = cache.get(key);
            return cached == null ? null : String.valueOf(cached);
        }
        var value = context.section(key);
        if (value == null) {
            val literal = context.tooltipText(key);
            if (literal != null) return literal;
            value = context.variable(key);
        }
        if (value == null) {
            // A single colon belongs to private keys first. Do not split namespaced IDs or underscores.
            if (key.regionMatches(true, 0, "nbt:", 0, 4)) return parseNodeSpec("nbt::" + key.substring(4), context, depth);
            if (key.regionMatches(true, 0, "data:", 0, 5)) return parseNodeSpec("data::" + key.substring(5), context, depth);
            return null;
        }
        int before = context.itemTextReads();
        String result;
        if (value instanceof Map<?, ?> raw) {
            val config = new LinkedHashMap<String, Object>();
            for (val entry : raw.entrySet()) config.put(String.valueOf(entry.getKey()), entry.getValue());
            val type = String.valueOf(config.getOrDefault("type", "")).toLowerCase(Locale.ROOT);
            val parser = getNodeParser(type);
            result = parser == null ? null : parser.parse(context, config);
        } else {
            result = parseValue(String.valueOf(value), context, depth);
        }
        if (result != null && before == context.itemTextReads()) cache.put(key, result);
        return result;
    }
}
