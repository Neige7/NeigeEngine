package pers.neige.engine.manager;

import org.bukkit.entity.Player;
import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.neigeitems.action.Condition;
import pers.neige.neigeitems.manager.BaseActionManager;

/** NeigeItems-backed action manager for GUI configuration actions. */
public final class GuiActionManager extends BaseActionManager {
    @Getter
    private final @NonNull NeigeEnginePlugin plugin;

    public GuiActionManager(@NonNull NeigeEnginePlugin plugin) {
        super(plugin);
        this.plugin = plugin;
        loadJSLib("NeigeItems", "JavaScriptLib/lib.js");
        addConsumer("gui-record", true, (context, content) -> record(context.getPlayer(), content));
        addConsumer("close", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) plugin.guiManager().close(player, "action");
        });
        addConsumer("set-output", true, (context, content) -> setOutput(context, content, value -> value));
        addConsumer("set-output-int", true, (context, content) -> setOutput(context, content, Integer::parseInt));
        addConsumer("set-output-long", true, (context, content) -> setOutput(context, content, Long::parseLong));
        addConsumer("set-output-double", true, (context, content) -> setOutput(context, content, Double::parseDouble));
        addNodeParser(new PostMapParser(this, "input"));
        addNodeParser(new PostMapParser(this, "output"));
    }

    /** Only omitted guards may be unconditional. The YAML loader rejects explicit null before Bukkit discards it. */
    public @Nullable Condition compileGuard(@Nullable Object value) {
        if (value == null) return null;
        if (!(value instanceof String script) || script.isBlank()) throw new IllegalArgumentException("条件应为非空脚本字符串");
        val guard = new Condition(this, script);
        if (guard.getCondition() == null) throw new IllegalArgumentException("条件无法编译");
        return guard;
    }

    public void record(@Nullable Player player, @NonNull String marker) {
        plugin.recordEvent("script:" + (player == null ? "none" : player.getName()) + ":" + marker);
    }

    public void setVariable(@Nullable Player player, @NonNull String key, @NonNull String value) {
        if (player != null) plugin.guiManager().setVariable(player, key, value);
    }

    @SuppressWarnings("unchecked")
    private void setOutput(@NonNull pers.neige.neigeitems.action.ActionContext context,
                           @NonNull String content,
                           @NonNull java.util.function.Function<String, Object> parser) {
        int split = content.indexOf(' ');
        val output = context.getParams() == null ? null
            : (Map<String, Object>) context.getParams().get("output");
        if (split < 1 || output == null) return;
        val value = content.substring(split + 1);
        try {
            output.put(content.substring(0, split), parser.apply(value));
        } catch (NumberFormatException error) {
            output.put(content.substring(0, split), value);
        }
    }
}
