package pers.neige.engine.manager;

import java.io.IOException;
import java.nio.file.Path;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentMap;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.variable.VariableTree;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.neigeitems.action.evaluator.Evaluator;
import pers.neige.neigeitems.action.node.NodeParser;
import pers.neige.neigeitems.manager.ActionManager;
import pers.neige.neigeitems.manager.BaseActionManager;
import pers.neige.neigeitems.manager.SectionManager;

/** Server-only variable configuration. Registrations look up one immutable catalog per request. */
@RequiredArgsConstructor
public final class ServerVariables {
    record Key(boolean papi, @NonNull String id) {}
    record Definition(@NonNull String author, @NonNull String version, @NonNull VariableTree<Evaluator<String>> tree) {}

    private final @NonNull GuiActionManager actions;
    private final @NonNull Map<Key, Runnable> registrations = new LinkedHashMap<>();
    private volatile @NonNull Map<Key, Definition> current = Map.of();
    private final @NonNull ThreadLocal<Set<Key>> evaluating = ThreadLocal.withInitial(HashSet::new);

    public synchronized boolean reload() {
        val next = new LinkedHashMap<Key, Definition>();
        val added = new LinkedHashMap<Key, Runnable>();
        val plugin = actions.getPlugin();
        try {
            val root = plugin.getDataFolder().toPath();
            load(next, root, ConfigFolder.SERVER_NODES);
            load(next, root, ConfigFolder.PAPI);
            for (val entry : next.entrySet()) {
                val key = entry.getKey();
                if (registrations.containsKey(key)) continue;
                added.put(key, key.papi() ? PapiVariable.install(this, key, entry.getValue()) : installNode(key));
            }
        } catch (IOException | ReflectiveOperationException | RuntimeException | LinkageError error) {
            added.values().forEach(Runnable::run);
            val detail = error instanceof ReflectiveOperationException ? "当前 NeigeItems 不支持安全注销节点"
                : error instanceof IllegalArgumentException || error instanceof IOException
                ? error.getMessage() : error.getClass().getSimpleName();
            plugin.getLogger().warning("自定义变量或节点启用失败，保留旧配置。 " + detail);
            return false;
        }
        registrations.putAll(added);
        publish(Map.copyOf(next));
        return true;
    }

    public synchronized void close() {
        publish(Map.of());
    }

    private void publish(@NonNull Map<Key, Definition> next) {
        current = next;
        registrations.entrySet().removeIf(entry -> {
            if (next.containsKey(entry.getKey())) return false;
            entry.getValue().run();
            return true;
        });
    }

    private void load(@NonNull Map<Key, Definition> target, @NonNull Path root,
                      @NonNull ConfigFolder folder) throws IOException {
        val configs = folder.load(root);
        val papi = folder == ConfigFolder.PAPI;
        for (val id : configs.getKeys(false)) {
            val config = configs.getConfigurationSection(id);
            if (config == null) throw new IllegalArgumentException("变量配置节不正确 " + id);
            if (!config.getBoolean("enabled", true)) continue;
            if (papi && !Bukkit.getPluginManager().isPluginEnabled("PlaceholderAPI")) {
                actions.getPlugin().getLogger().warning("PlaceholderAPI 未启用，跳过 papi/ 中的变量，服务端节点仍可用。");
                return;
            }
            val tree = VariableTree.compile(id, GuiManager.rawMap(config), raw -> {
                val evaluator = actions.createStringEvaluator(raw);
                if (evaluator == actions.NULL_STRING_EVALUATOR) throw new IllegalArgumentException("求值器无效 " + id);
                return evaluator;
            });
            target.put(new Key(papi, id), new Definition(config.getString("author", "NeigeEngine"),
                config.getString("version", actions.getPlugin().getPluginMeta().getVersion()), tree));
        }
    }

    @Nullable Definition definition(@NonNull Key key) { return current.get(key); }

    @Nullable String evaluate(@NonNull Key key, @NonNull ActionContext parent, @NonNull String params) {
        val definition = current.get(key);
        if (definition == null) return null;
        val active = evaluating.get();
        if (active.size() >= 32 || !active.add(key)) return "";
        try {
            val parsed = definition.tree().parse(params);
            if (parsed == null) return null;
            val global = new HashMap<>(parent.getGlobal());
            val bindings = parent.getParams() == null ? new HashMap<String, Object>() : new HashMap<>(parent.getParams());
            parsed.args().forEach((name, value) -> {
                if (value == null) {
                    global.remove(name);
                    bindings.remove(name);
                } else {
                    global.put(name, value);
                    bindings.put(name, value);
                }
            });
            val context = new ActionContext(parent.getCaster(), global, bindings);
            return parsed.value().get(context);
        } finally {
            active.remove(key);
            if (active.isEmpty()) evaluating.remove();
        }
    }

    private @NonNull Runnable installNode(@NonNull Key key) throws ReflectiveOperationException {
        val engine = registry(actions);
        val items = registry(ActionManager.INSTANCE);
        val id = key.id();
        val node = new NodeParser(actions) {
            @Override public @NonNull String getId() { return id; }
            @Override public @Nullable String parse(@NonNull ActionContext context) { return parse(context, ""); }
            @Override public @Nullable String parse(@NonNull ActionContext context, @NonNull String params) {
                return evaluate(key, context, params);
            }
        };
        if (SectionManager.INSTANCE.getSectionParsers().containsKey(id) || engine.putIfAbsent(id, node) != null) {
            throw new IllegalArgumentException("节点标识已占用 " + id);
        }
        if (items.putIfAbsent(id, node) != null) {
            engine.remove(id, node);
            throw new IllegalArgumentException("NeigeItems 节点标识已占用 " + id);
        }
        return () -> {
            items.remove(id, node);
            engine.remove(id, node);
        };
    }

    // This NeigeItems version exposes addNodeParser, but has no unregister API. Only touch the two
    // concurrent instance registries by identity. Never replace a parser or mutate the static alias table.
    @SuppressWarnings("unchecked")
    private static @NonNull ConcurrentMap<String, NodeParser> registry(@NonNull BaseActionManager manager)
        throws ReflectiveOperationException {
        val field = BaseActionManager.class.getDeclaredField("nodeParsers");
        if (!field.trySetAccessible() || !(field.get(manager) instanceof ConcurrentMap<?, ?> map)) {
            throw new IllegalArgumentException("当前 NeigeItems 不支持安全注销节点");
        }
        return (ConcurrentMap<String, NodeParser>) map;
    }
}
