package pers.neige.engine.effect;

import pers.neige.engine.platform.ServerAccess;

import io.papermc.paper.event.player.PlayerUntrackEntityEvent;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiFunction;
import java.util.function.BiPredicate;
import java.util.regex.Pattern;
import lombok.NonNull;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.entity.LivingEntity;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.server.PluginDisableEvent;
import org.bukkit.event.server.PluginEnableEvent;
import org.bukkit.plugin.Plugin;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.result.Results;

/** Optional server integrations. No packet provides a provider name, NPC id or skill name. */
public final class IntegrationManager implements Listener {
    private static final @NonNull Pattern PROVIDER = Pattern.compile("[a-z0-9_-]{1,48}");
    private static final @NonNull Pattern ID = Pattern.compile("[a-zA-Z0-9_-]{1,64}");
    private record Provider<T>(@NonNull Plugin owner, @NonNull T handler, @NonNull UUID token) {}
    private final @NonNull Map<String, Provider<BiFunction<Player, String, LivingEntity>>> npcs = new ConcurrentHashMap<>();
    private final @NonNull Map<String, Provider<BiPredicate<Player, String>>> skills = new ConcurrentHashMap<>();
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull EffectManager effects;
    private volatile boolean closed;

    public IntegrationManager(@NonNull NeigeEnginePlugin plugin, @NonNull GuiActionManager actions,
                              @NonNull EffectManager effects) {
        this.plugin = plugin;
        this.effects = effects;
        actions.addFunction("npc-model", false, (context, text) ->
            CompletableFuture.completedFuture(Results.fromBoolean(npcModel(context.getPlayer(), text))));
        actions.addFunction("cast-skill", false, (context, text) ->
            CompletableFuture.completedFuture(Results.fromBoolean(castSkill(context.getPlayer(), text))));
        val plugins = plugin.getServer().getPluginManager();
        plugins.registerEvents(this, plugin);
        connect(plugins.getPlugin("Citizens"));
        connect(plugins.getPlugin("MythicMobs"));
    }

    /** Register a server-owned resolver, returning an idempotent unregister handle. */
    public @NonNull Runnable registerNpc(@NonNull Plugin owner, @NonNull String id,
                                         @NonNull BiFunction<Player, String, LivingEntity> resolve) {
        return register(npcs, id, new Provider<>(owner, resolve, UUID.randomUUID()));
    }

    /** A skill must return true to continue the caller's action list. */
    public @NonNull Runnable registerSkill(@NonNull Plugin owner, @NonNull String id,
                                           @NonNull BiPredicate<Player, String> cast) {
        return register(skills, id, new Provider<>(owner, cast, UUID.randomUUID()));
    }

    private <T> @NonNull Runnable register(@NonNull Map<String, Provider<T>> providers, @NonNull String id,
                                           @NonNull Provider<T> provider) {
        if (closed || !provider.owner.isEnabled()) throw new IllegalStateException("Inactive plugin");
        if (!PROVIDER.matcher(id).matches()
            || id.equals("citizens") && !provider.owner.getName().equals("Citizens")
            || id.equals("mythicmobs") && !provider.owner.getName().equals("MythicMobs")
            || providers.putIfAbsent(id, provider) != null) {
            throw new IllegalArgumentException("Invalid or duplicate provider");
        }
        return () -> remove(providers, id, provider);
    }

    private void remove(@NonNull Map<String, ?> providers, @NonNull String id, @NonNull Provider<?> provider) {
        if (providers.remove(id, provider) && providers == npcs && plugin.isEnabled()) effects.restoreModels(provider.token);
    }

    public boolean npcModel(@Nullable Player viewer, @NonNull String command) {
        return execute(viewer, command, true);
    }

    public boolean castSkill(@Nullable Player caster, @NonNull String command) {
        return execute(caster, command, false);
    }

    record Request(@NonNull String provider, @NonNull String id, @NonNull String model) {
        static @Nullable Request parse(@NonNull String command, boolean npc) {
            if (command.length() > 256) return null;
            val args = command.trim().split("\\s+");
            if (args.length < 2 || !PROVIDER.matcher(args[0]).matches() || !ID.matcher(args[1]).matches()) return null;
            if (!npc) return args.length == 2 ? new Request(args[0], args[1], "") : null;
            if (args.length == 3 && args[2].equals("restore")) return new Request(args[0], args[1], "restore");
            if (args.length == 4 && args[2].equals("set")) return new Request(args[0], args[1], "set " + args[3]);
            return null;
        }

        @NonNull String permission() {
            return "neigeengine." + (model.isEmpty() ? "skill." : "npc.") + provider + "." + id.toLowerCase(Locale.ROOT);
        }
    }

    private boolean execute(@Nullable Player viewer, @NonNull String command, boolean npc) {
        val request = Request.parse(command, npc);
        if (closed || viewer == null || request == null || !Bukkit.isOwnedByCurrentRegion(viewer)
            || !viewer.isOnline() || viewer.isDead()) return false;
        val link = effects.link(viewer);
        if (link == null || !link.ready()) return false;
        String status;
        try {
            if (!viewer.hasPermission(request.permission())) status = "denied";
            else if (npc) status = model(viewer, request, link);
            else {
                val provider = skills.get(request.provider);
                if (provider == null || !provider.owner.isEnabled()) status = "unavailable";
                else status = provider.handler.test(viewer, request.id) && skills.get(request.provider) == provider
                    && effects.link(viewer) == link ? "ok" : "rejected";
            }
        } catch (RuntimeException | LinkageError failure) {
            status = "error";
            plugin.getLogger().warning("接入失败 " + request.provider + " " + failure.getClass().getSimpleName());
        }
        plugin.recordEvent("integration:" + (npc ? "npc:" : "skill:") + request.provider + ":" + request.id + ":" + status);
        return status.equals("ok");
    }

    private @NonNull String model(@NonNull Player viewer, @NonNull Request request, @NonNull ClientLink link) {
        val provider = npcs.get(request.provider);
        if (provider == null || !provider.owner.isEnabled()) return "unavailable";
        val target = provider.handler.apply(viewer, request.id);
        if (target == null || target == viewer || npcs.get(request.provider) != provider || effects.link(viewer) != link
            || !Bukkit.isOwnedByCurrentRegion(target) || !target.isValid() || target.isDead()
            || target.getWorld() != viewer.getWorld() || !viewer.canSee(target)
            || !ServerAccess.tracked(target, viewer)) return "rejected";
        return effects.model(viewer, target.getUniqueId(), request.model, provider.token) ? "ok" : "rejected";
    }

    @EventHandler
    public void untrack(@NonNull PlayerUntrackEntityEvent event) {
        effects.forgetModel(event.getPlayer(), event.getEntity().getUniqueId());
    }

    @EventHandler
    public void enabled(@NonNull PluginEnableEvent event) {
        connect(event.getPlugin());
    }

    @EventHandler
    public void disabled(@NonNull PluginDisableEvent event) {
        val owner = event.getPlugin();
        npcs.forEach((id, provider) -> { if (provider.owner == owner) remove(npcs, id, provider); });
        skills.forEach((id, provider) -> { if (provider.owner == owner) remove(skills, id, provider); });
    }

    private void connect(@Nullable Plugin dependency) {
        if (dependency == null || !dependency.isEnabled()) return;
        try {
            switch (dependency.getName()) {
                case "Citizens" -> registerNpc(dependency, "citizens", OptionalHooks.citizens(dependency));
                case "MythicMobs" -> {
                    registerSkill(dependency, "mythicmobs", OptionalHooks.mythic(dependency));
                    try {
                        registerNpc(dependency, "mythicmobs", OptionalHooks.mythicNpc(dependency));
                    } catch (ReflectiveOperationException | LinkageError failure) {
                        plugin.getLogger().warning("MythicMobs 缺少生物查询接口，仅启用技能接入");
                    }
                }
                default -> { return; }
            }
            plugin.getLogger().info("已接入 " + dependency.getName() + " " + dependency.getPluginMeta().getVersion());
        } catch (ReflectiveOperationException | RuntimeException | LinkageError failure) {
            plugin.getLogger().warning("无法接入 " + dependency.getName() + " " + failure.getClass().getSimpleName());
        }
    }

    public void close() {
        closed = true;
        npcs.clear();
        skills.clear();
    }
}
