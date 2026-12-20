package pers.neige.engine.manager;

import java.util.Map;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.bukkit.Bukkit;
import org.bukkit.entity.Player;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.data.GuiPostHandler;
import pers.neige.engine.user.GuiInstance;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.ActionContext;

/** Server-side request/response handlers for the client post bridge. */
@Getter
@RequiredArgsConstructor
public final class PostManager {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    /** Reload remains as a compatibility hook; post handlers are loaded with GUI definitions. */
    @Deprecated
    public void reload() {
        plugin.recordEvent("post-reload:gui-bound");
    }

    public void handle(@NonNull Player player, @NonNull NbtCompound request) {
        val requestId = request.getString("request-id", "");
        val guiId = request.getString("gui-id", request.getString("gui", ""));
        val channel = request.getString("channel", "").toLowerCase(java.util.Locale.ROOT);
        val session = request.getString("session", "");
        val instance = session.isBlank() ? null : plugin.guiManager().findInstance(player, guiId, session);
        val handler = instance == null ? null : instance.definition.postHandlers.get(channel);
        if (instance == null) {
            send(player, requestId, Map.of(), "gui-not-active");
            return;
        }
        instance.variableBatch.flush();
        if (handler == null) {
            send(player, requestId, Map.of(), "unknown-channel");
            return;
        }
        val inputTag = request.getCompound("input");
        val input = inputTag == null ? new java.util.LinkedHashMap<String, Object>() : inputTag.toJava();
        val output = new java.util.concurrent.ConcurrentHashMap<String, Object>();
        val params = new java.util.LinkedHashMap<String, Object>();
        params.put("input", input);
        params.put("output", output);
        params.put("channel", channel);
        val context = instance.actionContext(actions, params);
        try {
            Action action = handler.getActions();
            if (handler.getCondition() != null) {
                action = handler.getCondition().easyCheck(context)
                    ? handler.getActions() : handler.getDeny();
            }
            action.evalAsyncSafe(context).whenComplete((result, error) -> reply(instance, guiId, requestId, output, error));
        } catch (Throwable error) {
            reply(instance, guiId, requestId, output, error);
        }
    }

    private void reply(@NonNull GuiInstance instance, @NonNull String guiId, @NonNull String requestId,
                       @NonNull Map<String, Object> output, @Nullable Throwable error) {
        Runnable response = () -> {
            // A delayed action can outlive its screen or overlay, even after a reopen under the same ID.
            if (!instance.player.isOnline()
                || plugin.guiManager().findInstance(instance.player, guiId, instance.sessionId) != instance) return;
            instance.variableBatch.flush();
            send(instance.player, requestId, output, error == null ? "" : error.getClass().getSimpleName());
        };
        if (Bukkit.isOwnedByCurrentRegion(instance.player)) response.run();
        else instance.player.getScheduler().execute(plugin, response, null, 1L);
    }

    private void send(@NonNull Player player, @NonNull String requestId,
                      @NonNull Map<String, Object> output, @NonNull String error) {
        val data = new NbtCompound()
            .putString("request-id", requestId)
            .putCompound("output", NbtCompound.fromMap(output));
        if (!error.isBlank()) data.putString("error", error);
        plugin.sendPayload(player, "post-response", "post", data);
    }

}
