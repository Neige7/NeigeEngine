package pers.neige.engine.effect;

import com.germmc.mysqlsafermodified.utils.FoliaScheduler;
import io.papermc.paper.threadedregions.scheduler.ScheduledTask;
import java.io.IOException;
import java.lang.module.ModuleDescriptor.Version;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.Bukkit;
import org.bukkit.Material;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.event.HandlerList;
import org.bukkit.inventory.EquipmentSlot;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.block.CustomBlockSync;
import pers.neige.engine.effect.catalog.ClientNodeCatalog;
import pers.neige.engine.effect.catalog.EntityModelCatalog;
import pers.neige.engine.effect.catalog.EnvironmentAccess;
import pers.neige.engine.effect.catalog.EventCatalog;
import pers.neige.engine.effect.catalog.ItemModelCatalog;
import pers.neige.engine.effect.input.KeyBindings;
import pers.neige.engine.effect.input.KeyState;
import pers.neige.engine.effect.map.MapPolicy;
import pers.neige.engine.effect.navigation.NavigationCatalog;
import pers.neige.engine.effect.navigation.NavigationPackets;
import pers.neige.engine.effect.voice.VoiceChannel;
import pers.neige.engine.effect.weapon.WeaponAnimationCatalog;
import pers.neige.engine.effect.weapon.WeaponListener;
import pers.neige.engine.effect.weapon.WeaponRules;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ScenePlacement;
import pers.neige.engine.common.network.BlockAnimationCommand;
import pers.neige.engine.common.network.BlockModelCommand;
import pers.neige.engine.common.network.CameraCommand;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.LayerCommand;
import pers.neige.engine.common.network.PlayerControlCommand;
import pers.neige.engine.common.network.WeaponActionCommand;
import pers.neige.engine.common.network.ClientEventCommand;
import pers.neige.engine.common.network.EffectAnchor;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.common.network.MapImage;
import pers.neige.engine.common.network.NavigationCommand;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.event.ClientLinkEvent;
import pers.neige.engine.event.ClientKeyEvent;
import pers.neige.engine.manager.EntityConditionCatalog;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.Action;
import pers.neige.neigeitems.action.ActionContext;
import pers.neige.neigeitems.action.Condition;

/** Public presets travel to the client. Conditions and business actions stay on the server. */
public final class EffectManager {
    private static final @NonNull String ALIGN_PERMISSION = "neigeengine.map.align";
    private record Alignment(@NonNull String editor, @NonNull MapPolicy map, @NonNull MapImage image,
                             @NonNull String fingerprint, @NonNull UUID world, long openedAt) {}
    private record Binding(long cooldown, @Nullable Condition condition, @NonNull Action press, @NonNull Action release,
                           int threshold, @Nullable Action shortPress, @Nullable Action longPress) {}
    private record Catalog(@NonNull NbtCompound effects, @NonNull NbtCompound keys, @NonNull Map<String, Binding> bindings,
                           @NonNull Version minimum, int resourceVersion, @NonNull String profile, @NonNull ItemModelCatalog items,
                           @NonNull List<MapPolicy> maps, @NonNull NbtCompound events, @NonNull NbtCompound nodes,
                           @NonNull EnvironmentAccess environments, @Nullable VoiceChannel voice,
                           @NonNull WeaponRules weapons, @NonNull EntityModelCatalog entityModels,
                           @NonNull WeaponAnimationCatalog weaponAnimations, @NonNull NavigationPackets navigations) {}
    @RequiredArgsConstructor
    private static final class Session {
        private final @NonNull Player player;
        private final @NonNull Catalog catalog;
        private final @NonNull String manifest;
        private final @NonNull String revision = UUID.randomUUID().toString();
        private boolean scenePlacement;
        private int extraCapabilities;
        private boolean navigationStyles;
        private final @NonNull KeyState keys = new KeyState();
        private final @NonNull WeaponRules.Combo combo = new WeaponRules.Combo();
        private @Nullable WeaponState weapon;
        private final @NonNull Map<String, ScheduledTask> pending = new ConcurrentHashMap<>();
        private final @NonNull Map<UUID, UUID> modelOwners = new ConcurrentHashMap<>();
        private volatile @NonNull ClientLink link = ClientLink.waiting();
        private volatile CustomBlockSync.@Nullable View blocks;
        private @Nullable ScheduledTask timeout;
        private @Nullable MapPolicy map;
        private @Nullable MapImage mapImage;
        private @Nullable Alignment alignment;
        private boolean saving;
        private @Nullable UUID mapWorld;
        private @Nullable ScheduledTask mapWatch;
        private @Nullable ScheduledTask voiceWatch;
        private volatile VoiceChannel.@Nullable Member voice;
        private @Nullable ScheduledTask voiceTask;

        synchronized void cancel() {
            if (timeout != null) timeout.cancel();
            if (mapWatch != null) mapWatch.cancel();
            if (voiceWatch != null) voiceWatch.cancel();
            if (voiceTask != null) voiceTask.cancel();
            if (voice != null) voice.retire();
            if (weapon != null) weapon.stopWatching();
            pending.values().forEach(ScheduledTask::cancel);
            pending.clear();
        }
    }

    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    private final @NonNull Map<UUID, Session> sessions = new ConcurrentHashMap<>();
    // A client may still track an actor across an actor-only link refresh or reconnect.
    private final @NonNull AtomicLong weaponSequence = new AtomicLong();
    private final @NonNull WeaponListener.Phases weaponPhases = new WeaponListener.Phases(this);
    private volatile @NonNull Catalog catalog = new Catalog(new NbtCompound(), new NbtCompound(), Map.of(),
        Version.parse("1.0.0"), 0, "default", new ItemModelCatalog(new NbtCompound(), new NbtCompound(), new NbtCompound()),
        List.of(), new NbtCompound(), new NbtCompound(),
        new EnvironmentAccess(Map.of()), null, new WeaponRules(Map.of(), Set.of()),
        EntityModelCatalog.EMPTY, WeaponAnimationCatalog.EMPTY, new NavigationPackets(new NbtCompound()));

    public EffectManager(@NonNull NeigeEnginePlugin plugin, @NonNull GuiActionManager actions) {
        this.plugin = plugin;
        this.actions = actions;
        plugin.getServer().getPluginManager().registerEvents(new WeaponListener(this), plugin);
        actions.addConsumer("camera", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) camera(player, content);
        });
        actions.addConsumer("navigate", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) navigate(player, content);
        });
        actions.addConsumer("navigate-style", false, (context, content) -> {
            val player = context.getPlayer();
            val target = NavigationCommand.Styled.fromAction(content);
            if (player != null && target != null) navigate(player, target.command(), target.style());
        });
        actions.addConsumer("client-event", false, (context, content) -> {
            val viewer = context.getPlayer();
            if (viewer != null) event(viewer, content);
        });
        actions.addConsumer("costume", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) costume(player, player.getUniqueId(), content);
        });
        actions.addConsumer("block-model", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) block(player, content);
        });
        actions.addConsumer("block-animation", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) sendBlockAnimation(player, BlockAnimationCommand.parse(content));
        });
        actions.addConsumer("entity-model", false, (context, content) -> {
            val player = context.getPlayer();
            if (player != null) model(player, player.getUniqueId(), content);
        });
        for (val kind : java.util.List.of("attach-effect", "play-effect-at")) {
            actions.addConsumer(kind, false, (context, content) -> {
                val player = context.getPlayer();
                if (player == null) return;
                val anchor = EffectAnchor.parse(kind, content, player.getUniqueId());
                if (anchor != null) control(player, "play-effect", anchor.id(), anchor.data());
            });
        }
        for (val kind : java.util.List.of("play-effect", "stop-effect", "animate-model")) {
            actions.addConsumer(kind, false, (context, content) -> {
                val player = context.getPlayer();
                if (player != null) control(player, kind, content, new NbtCompound());
            });
        }
    }

    public static @NonNull NbtCompound publicData(@NonNull ConfigurationSection section) {
        val tag = new NbtCompound();
        section.getValues(false).forEach((key, value) -> {
            if (value instanceof ConfigurationSection nested) tag.putCompound(key, publicData(nested));
            else tag.put(key, value);
        });
        return tag;
    }

    public boolean reload() {
        val apply = prepareReload();
        if (apply == null) return false;
        apply.run();
        return true;
    }

    public @Nullable Runnable prepareReload() {
        return prepareReload(plugin.guiManager().itemConditions().getConditions());
    }

    public @Nullable Runnable prepareReload(@NonNull Map<String, ItemCondition> named) {
        return prepareReload(named, plugin.guiManager().entityConditions());
    }

    public @Nullable Runnable prepareReload(@NonNull Map<String, ItemCondition> named,
                                             @NonNull EntityConditionCatalog entities) {
        try {
            val root = plugin.getDataFolder().toPath();
            val presets = ConfigFolder.loadPresets(root);
            val bindings = ConfigFolder.KEYS.load(root);
            for (val id : presets.getKeys(false)) {
                val preset = presets.getConfigurationSection(id);
                if (id.isBlank() || id.contains(" ") || id.equals("*") || preset == null
                    || !preset.isString("type") || preset.getString("type", "").isBlank()) {
                    throw new IOException("场景预设 " + id + " 的标识或 type 不正确");
                }
            }
            val keys = new NbtCompound();
            val codes = new HashMap<String, String>();
            val compiled = new HashMap<String, Binding>();
            val enabled = KeyBindings.enabled(bindings);
            val weapons = WeaponRules.load(ConfigFolder.WEAPONS.load(root), enabled, actions, named);
            for (val id : enabled) {
                val entry = bindings.getConfigurationSection(id);
                val key = KeyBindings.compile(id, entry, codes);
                val cooldown = entry.getInt("cooldown-ticks", 2);
                if (cooldown < 0) throw new IOException("keys/ 中 " + id + " 的 cooldown-ticks 不能为负数");
                val threshold = entry.getInt("threshold-ticks", 10);
                if (threshold < 1 || threshold > 72000) throw new IOException("keys/ 中 " + id + " 的 threshold-ticks 应为 1 到 72000");
                compiled.put(id, new Binding(cooldown * 50_000_000L,
                    actions.compileGuard(entry.get("condition")),
                    actions.compile(entry.get("actions.server.press")),
                    actions.compile(entry.get("actions.server.release")), threshold,
                    entry.contains("actions.server.short") || weapons.inputs().contains("key:" + id + ":short")
                        ? actions.compile(entry.get("actions.server.short")) : null,
                    entry.contains("actions.server.long") || weapons.inputs().contains("key:" + id + ":long")
                        ? actions.compile(entry.get("actions.server.long")) : null));
                key.putInt("threshold-ticks", threshold);
                val client = entry.getConfigurationSection("actions.client");
                if (client != null) key.putCompound("actions", publicData(client));
                keys.putCompound(id, key);
            }
            val settings = plugin.getConfig();
            val minimum = ClientLink.version(settings.getString("client.minimum-version", "1.0.0"));
            val resourceVersion = settings.getInt("client.minimum-resource-version", 0);
            val profile = settings.getString("client.key-profile", "default");
            if (resourceVersion < 0 || !profile.matches("[a-zA-Z0-9_-]{1,64}")) {
                throw new IllegalArgumentException("Invalid client policy");
            }
            val items = ItemModelCatalog.load(ConfigFolder.ITEMS.load(root), named);
            val compiler = PlayerAccess.compiler(actions);
            val maps = MapPolicy.load(root, compiler);
            val events = EventCatalog.load(ConfigFolder.EVENTS.load(root));
            val nodes = ClientNodeCatalog.load(ConfigFolder.CLIENT_NODES.load(root));
            val effects = publicData(presets);
            for (val id : presets.getKeys(false)) {
                val data = effects.getCompound(id);
                if (!"model".equals(data.getString("type", ""))) continue;
                try {
                    LayerCommand.controllers(data);
                } catch (IllegalArgumentException error) {
                    throw new IOException("模型预设 " + id + " 的 animation-layers 配置无效");
                }
            }
            val entityModels = EntityModelCatalog.load(ConfigFolder.ENTITY_MODELS.load(root), entities, effects);
            val weaponAnimations = WeaponAnimationCatalog.load(ConfigFolder.WEAPON_ANIMATIONS.load(root), named, effects);
            val navigations = NavigationCatalog.load(ConfigFolder.NAVIGATIONS.load(root), effects);
            val next = new Catalog(effects, keys, Map.copyOf(compiled), minimum, resourceVersion, profile, items,
                maps, events, nodes, EnvironmentAccess.compile(effects, compiler),
                VoiceChannel.load(settings, ConfigFolder.VOICE_GROUPS.load(root), compiler), weapons, entityModels, weaponAnimations,
                new NavigationPackets(navigations));
            val blocks = plugin.getCustomBlocks().prepareReload(named, effects);
            if (blocks == null) return null;
            return () -> {
                blocks.run();
                apply(next);
            };
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("客户端策略、特效、物品或实体模型、地图、导航、按键、武器、语音或事件加载失败，保留原配置。"
                + (error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName()));
            return null;
        }
    }

    private void apply(@NonNull Catalog next) {
        if (next.weaponAnimations.phases() != catalog.weaponAnimations.phases()) {
            if (next.weaponAnimations.phases()) plugin.getServer().getPluginManager().registerEvents(weaponPhases, plugin);
            else HandlerList.unregisterAll(weaponPhases);
        }
        catalog = next;
        for (val player : Bukkit.getOnlinePlayers()) {
            player.getScheduler().run(plugin, task -> {
                if (catalog == next) sync(player);
            }, null);
        }
    }

    public void sync(@NonNull Player player) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> sync(player), null);
            return;
        }
        if (!player.isOnline()) return;
        val current = catalog;
        val session = new Session(player, current, expectedManifest());
        val previous = sessions.put(player.getUniqueId(), session);
        if (previous != null) {
            if (previous.player == player && previous.catalog == current) cancelWeapon(previous);
            previous.cancel();
        }
        plugin.sendPayload(player, "client-link", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("manifest", session.manifest).putString("server-version", plugin.getPluginMeta().getVersion()));
        session.timeout = player.getScheduler().runDelayed(plugin, ignored -> {
            if (sessions.get(player.getUniqueId()) != session || session.catalog != catalog
                || !session.link.isWaiting() || !session.manifest.equals(expectedManifest())) return;
            session.timeout = null;
            session.link = ClientLink.timedOut();
            plugin.recordEvent("client-link:" + player.getName() + ":" + session.link.status());
            plugin.sendPayload(player, "client-status", "effects", new NbtCompound().putString("revision", session.revision)
                .putString("status", session.link.status()));
            player.sendMessage("NeigeEngine 等待客户端超时，请在资源加载完成后执行 /neigeengine resources refresh 重试。");
            new ClientLinkEvent(player, ClientLinkEvent.Stage.TIMEOUT, session.link).call();
        }, null, 400L);
        if (previous != null && previous.player == player) {
            new ClientLinkEvent(player, ClientLinkEvent.Stage.RELOAD, session.link).call();
        }
    }

    private @NonNull String expectedManifest() {
        val resources = plugin.getResources();
        return resources != null && plugin.getConfig().getBoolean("resources.auto-sync", true)
            ? resources.getFingerprint() : "";
    }

    public void manifestChanged(@NonNull Player player) {
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player && session.catalog == catalog
            && (session.link.isTimedOut() || !session.manifest.equals(expectedManifest()))) sync(player);
    }

    private @Nullable Session currentSession(@NonNull Player player) {
        val session = sessions.get(player.getUniqueId());
        return session == null || session.player != player || session.catalog != catalog ? null : session;
    }

    public @Nullable ClientLink link(@NonNull Player player) {
        val session = currentSession(player);
        return session == null ? null : session.link;
    }

    public @NonNull Map<String, String> presetTypes() {
        val entries = catalog.effects;
        val types = new HashMap<String, String>();
        for (val id : entries.values().keySet()) types.put(id, entries.getCompound(id).getString("type", ""));
        return Map.copyOf(types);
    }

    public @NonNull Set<String> keyIds() { return Set.copyOf(catalog.bindings.keySet()); }

    public @NonNull Set<String> itemModelIds() { return Set.copyOf(catalog.items.all().values().keySet()); }

    public @NonNull Set<String> navigationIds() { return catalog.navigations.ids(); }

    @ApiStatus.Internal
    public @NonNull NbtCompound presets() {
        return catalog.effects;
    }

    public CustomBlockSync.@Nullable View blockView(@NonNull Player player, @NonNull NbtCompound presets) {
        val session = currentSession(player);
        return session != null && session.catalog.effects == presets && session.link.ready() ? session.blocks : null;
    }

    private CustomBlockSync.@Nullable View blockView(@NonNull Player player) {
        if (!plugin.isEnabled() || !Bukkit.isOwnedByCurrentRegion(player) || !player.isOnline()) return null;
        val blocks = plugin.getCustomBlocks();
        val sync = blocks == null ? null : blocks.sync();
        return sync == null ? null : blockView(player, sync.presets);
    }

    public @Nullable String blockSpeedRevision(@NonNull Player player) {
        val view = blockView(player);
        return view == null ? null : view.speedRevision();
    }

    @ApiStatus.Internal
    public void blockDig(@NonNull Player player, @NonNull GuiPacket packet) throws IOException {
        val view = blockView(player);
        if (view == null) return;
        val data = view.dig(packet);
        val manager = plugin.getCustomBlocks();
        if (data != null && manager != null) manager.blockDig(player, view.revision, data);
    }

    public boolean sendBlockProgress(@NonNull Player player, @NonNull String revision, @NonNull NbtCompound data) {
        if (!revision.equals(blockSpeedRevision(player))) return false;
        plugin.sendPayload(player, "block-dig", "effects", data.putString("revision", revision));
        return true;
    }

    /**
     * Read-only snapshot of the current ready session's extension bits, or zero for a stale or unready player.
     * May be read off-thread for diagnostics. Recheck on the player's owning thread before acting.
     */
    public int extraCapabilities(@NonNull Player player) {
        val session = currentSession(player);
        return session != null && session.link.ready() ? session.extraCapabilities : 0;
    }

    /**
     * Tests all requested extension bits in the current ready session. A stale player never matches.
     * Read-only on any thread, with the same snapshot lifetime as {@link #extraCapabilities(Player)}.
     */
    public boolean supportsExtra(@NonNull Player player, int features) {
        return ClientCapabilities.supportsExtra(extraCapabilities(player), features);
    }

    public void report(@NonNull Player player, @NonNull NbtCompound data) {
        if (!Bukkit.isOwnedByCurrentRegion(player) || !player.isOnline()) return;
        val session = sessions.get(player.getUniqueId());
        if (session == null || session.player != player || session.catalog != catalog
            || !session.link.accepts(session.revision, data)) return;
        if (!session.manifest.equals(expectedManifest())) return;
        val current = session.catalog;
        val link = ClientLink.check(data, session.manifest, current.minimum, current.resourceVersion);
        val reply = new NbtCompound().putString("revision", session.revision).putString("status", link.status());
        if (link.equals(session.link)) {
            // A retry needs its own acknowledgement to leave "reported" even when the refusal is unchanged.
            plugin.sendPayload(player, "client-status", "effects", reply);
            return;
        }
        if (session.timeout != null) {
            session.timeout.cancel();
            session.timeout = null;
        }
        // Publish this session's immutable extension bits through the volatile ready link.
        val extra = link.readExtra(data);
        session.scenePlacement = link.ready() && data.getBoolean(ScenePlacement.FEATURE, false);
        session.extraCapabilities = extra;
        session.link = link;
        plugin.recordEvent("client-link:" + player.getName() + ":" + link.status());
        if (!link.ready()) {
            player.sendMessage("NeigeEngine 暂停按键与场景功能 (" + link.status() + ")。需要客户端版本 "
                + current.minimum + " 或以上，资源版本至少为 " + current.resourceVersion + "。");
            plugin.sendPayload(player, "client-status", "effects", reply);
            new ClientLinkEvent(player, ClientLinkEvent.Stage.REJECTED, link).call();
            return;
        }
        if (link.supports(ClientCapabilities.ITEM_MODELS)) {
            reply.putCompound(ItemModelCatalog.modern(link) ? "item-model-rules" : "item-models", current.items.forClient(link));
        }
        plugin.guiManager().writeHealthBars(reply, link);
        current.entityModels.writeTo(reply, link);
        current.weaponAnimations.writeTo(reply, link, extra);
        if (link.supports(ClientCapabilities.WORLD_MAP)) {
            session.map = selectMap(session);
            mapData(session, reply);
        }
        if (link.supports(ClientCapabilities.WORLD_MAP) && !current.maps.isEmpty()) {
            session.mapWatch = player.getScheduler().runAtFixedRate(plugin, task -> {
                if (sessions.get(player.getUniqueId()) != session || session.catalog != catalog) {
                    task.cancel();
                    return;
                }
                val next = selectMap(session);
                if (next == session.map && player.getWorld().getUID().equals(session.mapWorld)) {
                    if (session.alignment != null && !canEdit(session, session.alignment)) {
                        finish(session, "stale", "地图、权限或校准会话已变化，请重新打开。");
                    }
                    if (next != null && link.supports(ClientCapabilities.IMAGE_MAP) && next.image().get() != session.mapImage) {
                        sendImage(session);
                    }
                    return;
                }
                session.alignment = null;
                session.map = next;
                val update = new NbtCompound().putString("revision", session.revision);
                mapData(session, update);
                plugin.sendPayload(player, "map-data", "map", update);
            }, null, 20L, 20L);
        }
        if (link.supports(ClientCapabilities.EVENTS)) reply.putCompound("events", EventCatalog.forClient(current.events, link));
        if (link.supports(ClientCapabilities.CLIENT_NODES) && !current.nodes.values().isEmpty()) {
            reply.putCompound("client-nodes", current.nodes);
        }
        if (current.voice != null && link.supports(ClientCapabilities.VOICE)) {
            boolean supportsGroups = link.supports(ClientCapabilities.VOICE_GROUPS);
            val member = current.voice.new Member(player.getUniqueId(), supportsGroups);
            session.voice = member;
            reply.putBoolean("voice-enabled", true);
            member.refreshGroups(rule -> rule.allows(player, actions), groups -> reply.putCompound("voice-groups", groups));
            if (supportsGroups && current.voice.hasGroups() && link.supports(ClientCapabilities.VOICE_GROUP_UPDATES)) {
                session.voiceWatch = player.getScheduler().runAtFixedRate(plugin, task -> {
                    if (sessions.get(player.getUniqueId()) != session || session.catalog != catalog) {
                        task.cancel();
                        return;
                    }
                    member.refreshGroups(rule -> rule.allows(player, actions), groups ->
                        plugin.sendPayload(player, "voice-groups", "effects", new NbtCompound()
                            .putString("revision", session.revision).putCompound("voice-groups", groups)));
                }, null, 20L, 20L);
            }
        }
        val visible = current.environments.visible(current.effects, link, extra, rule -> rule.allows(player, actions));
        reply.putCompound("presets", visible)
            .putCompound("keys", KeyBindings.visible(current.keys, link)).putString("key-profile", current.profile)
            .putBoolean("allow-remap", link.supports(ClientCapabilities.REMAP));
        val styles = current.navigations.attach(reply, link, extra, plugin.getLogger()::warning);
        plugin.sendPayload(player, "effect-data", "effects", reply);
        session.navigationStyles = styles;
        // A chunk callback must never send references before this session's model catalog.
        val blocks = plugin.getCustomBlocks();
        val sync = blocks == null ? null : blocks.sync();
        if (sync != null && sync.presets == current.effects) {
            session.blocks = CustomBlockSync.View.create(link, extra, session.revision, sync.channels);
        }
        new ClientLinkEvent(player, ClientLinkEvent.Stage.READY, link).call();
    }

    private void mapData(@NonNull Session session, @NonNull NbtCompound payload) {
        val world = session.player.getWorld();
        session.mapWorld = world.getUID();
        val scope = plugin.getServer().getPort() + "/" + session.mapWorld;
        payload.putString("map-scope", UUID.nameUUIDFromBytes(scope.getBytes(java.nio.charset.StandardCharsets.UTF_8)).toString())
            .putString("map-dimension", world.getKey().toString())
            .putInt("map-resource-version", session.catalog.resourceVersion);
        if (session.map != null) payload.putCompound("map", session.map.data());
        session.mapImage = session.map == null ? null : session.map.image().get();
        if (session.mapImage != null && session.link.supports(ClientCapabilities.IMAGE_MAP)) {
            payload.putCompound("map-image", session.mapImage.data());
        }
    }

    private void sendImage(@NonNull Session session) {
        val image = session.map.image().get();
        if (image == null) return;
        session.mapImage = image;
        plugin.sendPayload(session.player, "map-image", session.map.data().getString("id", ""),
            new NbtCompound().putString("revision", session.revision).putCompound("map-image", image.data()));
    }

    public void align(@NonNull Player player, @NonNull String id) {
        val session = sessions.get(player.getUniqueId());
        if (!player.hasPermission(ALIGN_PERMISSION) || session == null || session.player != player || session.catalog != catalog
            || session.saving || !session.link.ready() || !session.link.supports(ClientCapabilities.IMAGE_MAP)
            || session.map == null || session.map != selectMap(session) || session.map.file() == null
            || !id.equals(session.map.data().getString("id", "")) || !player.getWorld().getUID().equals(session.mapWorld)) {
            plugin.recordEvent("map-align:" + player.getName() + ":denied");
            player.sendMessage("无法校准，请检查管理员权限、客户端版本及当前世界生效的图片地图。");
            return;
        }
        val map = session.map;
        val image = map.image().get();
        if (image == null) return;
        if (image != session.mapImage) sendImage(session);
        val editor = UUID.randomUUID().toString();
        session.alignment = new Alignment(editor, map, image, map.file().fingerprint(), session.mapWorld, System.nanoTime());
        plugin.sendPayload(player, "map-align", id, new NbtCompound()
            .putString("revision", session.revision).putString("editor", editor));
        plugin.recordEvent("map-align:" + player.getName() + ":opened");
    }

    private boolean canEdit(@NonNull Session session, @NonNull Alignment edit) {
        val player = session.player;
        return session.catalog == catalog && session.map == edit.map && session.map == selectMap(session)
            && player.getWorld().getUID().equals(edit.world) && player.hasPermission(ALIGN_PERMISSION)
            && session.map.image().get() == edit.image && System.nanoTime() - edit.openedAt < 300_000_000_000L;
    }

    public void alignReply(@NonNull Player player, @NonNull String id, @NonNull NbtCompound data) {
        val session = sessions.get(player.getUniqueId());
        if (session == null || session.player != player || !session.revision.equals(data.getString("revision", ""))) return;
        val edit = session.alignment;
        if (edit == null || session.saving || !edit.editor.equals(data.getString("editor", ""))
            || !id.equals(edit.map.data().getString("id", ""))) return;
        if (!data.getBoolean("save", false)) {
            finish(session, "cancelled", "");
            return;
        }
        if (!canEdit(session, edit)) {
            finish(session, "stale", "地图、权限或校准会话已变化，请重新打开。");
            return;
        }
        final MapImage next;
        try {
            next = edit.image.at(data.getDouble("offset-x", Double.NaN), data.getDouble("offset-z", Double.NaN));
        } catch (IllegalArgumentException invalid) {
            finish(session, "conflict", "地图偏移无效。");
            return;
        }
        session.saving = true;
        FoliaScheduler.runAsync(plugin, () -> {
            byte[] changed;
            try {
                changed = edit.map.file().prepare(edit.fingerprint, id, edit.image, next);
            } catch (IOException | RuntimeException error) {
                changed = null;
            }
            val bytes = changed;
            FoliaScheduler.runEntity(plugin, player, () -> commit(session, edit, id, next, bytes), () -> {});
        });
    }

    private void commit(@NonNull Session session, @NonNull Alignment edit, @NonNull String id, @NonNull MapImage next,
                        byte @Nullable [] changed) {
        session.saving = false;
        // Serialize the final check and file replacement with administrative configuration reloads.
        synchronized (plugin) {
            if (sessions.get(session.player.getUniqueId()) != session || session.alignment != edit) return;
            if (!canEdit(session, edit)) {
                finish(session, "stale", "地图、权限或校准会话已变化，请重新打开。");
                return;
            }
            try {
                if (changed == null) throw new IOException("地图文件无法更新");
                edit.map.file().save(edit.fingerprint, changed);
                edit.map.image().set(next);
            } catch (IOException | RuntimeException error) {
                finish(session, "conflict", "保存失败，请检查地图文件、偏移和写入权限。若文件有改动，请重载后重新校准。");
                return;
            }
        }
        finish(session, "saved", "已保存地图 " + id + " 的偏移。");
        sendImage(session);
    }

    private void finish(@NonNull Session session, @NonNull String result, @NonNull String message) {
        val edit = session.alignment;
        session.alignment = null;
        plugin.recordEvent("map-align:" + session.player.getName() + ":" + result);
        if (!message.isEmpty()) session.player.sendMessage(message);
        plugin.sendPayload(session.player, "map-align-result", edit.map.data().getString("id", ""), new NbtCompound()
            .putString("revision", session.revision).putString("editor", edit.editor).putString("result", result));
    }

    private @Nullable MapPolicy selectMap(@NonNull Session session) {
        val world = session.player.getWorld().getName();
        for (val policy : session.catalog.maps) if (policy.allows(world, rule -> rule.allows(session.player, actions))) return policy;
        return null;
    }

    public void quit(@NonNull Player player) {
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player && sessions.remove(player.getUniqueId(), session)) {
            cancelWeapon(session);
            session.cancel();
        }
    }

    public @NonNull String voiceState(@Nullable Player player) {
        val session = player == null ? null : sessions.get(player.getUniqueId());
        if (session == null || session.catalog != catalog || session.voice == null) return "{\"enabled\":false,\"participants\":0}";
        return session.voice.state();
    }

    public void voice(@NonNull Player player, @NonNull GuiPacket packet) {
        val session = sessions.get(player.getUniqueId());
        if (session == null || session.player != player || session.catalog != catalog || session.voice == null
            || !session.revision.equals(packet.guiId())) return;
        val member = session.voice;
        synchronized (session) {
            if (!member.accept(packet.data(), System.nanoTime())) return;
            if (!member.joined()) {
                if (session.voiceTask != null) session.voiceTask.cancel();
                session.voiceTask = null;
            } else if (session.voiceTask == null) {
                session.voiceTask = player.getScheduler().runAtFixedRate(plugin, task -> {
                    if (session.catalog != catalog || sessions.get(player.getUniqueId()) != session) {
                        member.retire();
                        task.cancel();
                        return;
                    }
                    val location = player.getLocation();
                    member.tick(new VoiceChannel.Position(player.getWorld().getUID(), location.getX(), location.getY(),
                        location.getZ(), System.nanoTime()), rule -> rule.allows(player, actions), response -> {
                        try {
                            val bytes = new GuiPacket("voice", session.revision, response.encode()).encode();
                            player.sendPluginMessage(plugin, NeigeEnginePlugin.CHANNEL, bytes);
                        } catch (IOException error) {
                            member.retire();
                            task.cancel();
                        }
                    });
                    if (!member.joined()) {
                        synchronized (session) {
                            if (session.voiceTask == task && !member.joined()) {
                                session.voiceTask = null;
                                task.cancel();
                            }
                        }
                    }
                }, member::retire, 1L, 1L);
                if (session.voiceTask == null) member.retire();
            }
        }
    }

    public void interruptWeapon(@NonNull Player player) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> interruptWeapon(player), null);
            return;
        }
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player) {
            session.combo.reset();
            cancelWeapon(session);
        }
    }

    record WeaponOrigin(String ownerRevision, UUID world, double x, double y, double z) {
        boolean includes(UUID other, double vx, double vy, double vz) {
            double dx = vx - x, dy = vy - y, dz = vz - z;
            return world.equals(other) && dx * dx + dy * dy + dz * dz <= 128 * 128;
        }
    }

    record WeaponShot(UUID projectile, String hand, String item, int tick) {}

    /** A separate ticket for each viewer and charge. Only the viewer's region changes its flags. */
    @RequiredArgsConstructor
    static final class WeaponTicket {
        final String revision;
        boolean sent;
        private boolean closed;

        boolean pending(String current) {
            return revision.equals(current) && !closed && !sent;
        }

        boolean finish(String current) {
            if (!revision.equals(current) || closed) return false;
            closed = true; // Also suppress a queued charge if its cancellation ran first.
            return sent;
        }
    }

    @RequiredArgsConstructor
    static final class WeaponCharge {
        final WeaponActionCommand action;
        final Map<UUID, WeaponTicket> audience = new HashMap<>();
    }

    record WeaponBroadcast(WeaponActionCommand action, @Nullable WeaponOrigin origin,
                           @Nullable WeaponActionCommand outside) {
        @Nullable WeaponActionCommand select(String revision, boolean visible,
                                              @Nullable WeaponTicket previous, @Nullable WeaponTicket next) {
            val sent = previous != null && previous.finish(revision);
            if (origin == null) return sent ? action : null;
            if (!visible || next != null && !next.pending(revision)) return sent ? outside : null;
            return action;
        }
    }

    /** One pending projectile and one use monitor per active owner, confined to its region. */
    static final class WeaponState {
        private @Nullable ScheduledTask watch;
        private @Nullable WeaponShot pending;
        private @Nullable WeaponShot released;
        private @Nullable WeaponCharge charge;

        @Nullable WeaponCharge replaceCharge(@Nullable WeaponCharge next) {
            val previous = charge;
            charge = next;
            return previous;
        }

        void stopWatching() {
            if (watch != null) watch.cancel();
            watch = null;
        }

        void prepare(WeaponShot shot) {
            pending = shot;
        }

        @Nullable WeaponShot confirm(UUID projectile, int tick) {
            val shot = pending;
            if (shot == null || !shot.projectile.equals(projectile) || shot.tick != tick) return null;
            pending = null;
            // A multishot crossbow spawns several projectiles during one release.
            if (released != null && released.tick == tick && released.item.equals(shot.item)
                && released.hand.equals(shot.hand)) return null;
            released = shot;
            return shot;
        }
    }

    private @Nullable Session weaponOwner(Player player, String item) {
        val session = currentSession(player);
        if (session == null || !session.catalog.weaponAnimations.accepts(item) || !session.link.ready()
            || !player.isOnline() || player.isDead()) return null;
        if (session.weapon == null) session.weapon = new WeaponState();
        return session;
    }

    /** Interaction is only an intent. Check the actual raised hand on the following owner tick. */
    @ApiStatus.Internal
    public void watchWeapon(@NonNull Player player, @NonNull Material material) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> watchWeapon(player, material), null);
            return;
        }
        val item = material.getKey().toString();
        val owner = weaponOwner(player, item);
        if (owner == null || owner.weapon.watch != null) return;
        val state = owner.weapon;
        state.watch = player.getScheduler().runAtFixedRate(plugin, task -> {
            if (currentSession(player) != owner || task != state.watch) {
                task.cancel();
                return;
            }
            if (!player.isOnline() || player.isDead() || !player.isHandRaised()
                || player.getActiveItem().getType() != material) {
                cancelWeapon(owner);
                return;
            }
            val hand = player.getHandRaised() == EquipmentSlot.OFF_HAND ? "off" : "main";
            if (state.charge != null) {
                if (!hand.equals(state.charge.action.hand())) cancelWeapon(owner);
                return;
            }
            sendWeapon(owner, new WeaponActionCommand(player.getUniqueId(), weaponSequence.incrementAndGet(),
                "charge", hand, item));
        }, null, 1L, 1L);
    }

    /** Paper fires bow/throw events before spawn. Remember only the candidate, never generate a projectile. */
    @ApiStatus.Internal
    public void prepareWeaponShot(@NonNull Player player, @NonNull UUID projectile, @NonNull String item,
                                  @Nullable EquipmentSlot slot) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> prepareWeaponShot(player, projectile, item, slot), null);
            return;
        }
        val owner = weaponOwner(player, item);
        if (owner == null) return;
        val inventory = player.getInventory();
        boolean off = slot == EquipmentSlot.OFF_HAND || slot == null && (player.isHandRaised()
            ? player.getHandRaised() == EquipmentSlot.OFF_HAND
            : !inventory.getItemInMainHand().getType().getKey().toString().equals(item)
                && inventory.getItemInOffHand().getType().getKey().toString().equals(item));
        owner.weapon.prepare(new WeaponShot(projectile, off ? "off" : "main", item, player.getTicksLived()));
    }

    @ApiStatus.Internal
    public void confirmWeaponShot(@NonNull Player player, @NonNull UUID projectile) {
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> confirmWeaponShot(player, projectile), null);
            return;
        }
        val owner = currentSession(player);
        if (owner == null || owner.weapon == null || !owner.link.ready()) return;
        val shot = owner.weapon.confirm(projectile, player.getTicksLived());
        if (shot == null) return;
        owner.weapon.stopWatching();
        sendWeapon(owner, new WeaponActionCommand(player.getUniqueId(), weaponSequence.incrementAndGet(),
            "release", shot.hand, shot.item, projectile));
    }

    private WeaponActionCommand cancelCommand(WeaponCharge charge) {
        val action = charge.action;
        return new WeaponActionCommand(action.target(), weaponSequence.incrementAndGet(),
            "cancel", action.hand(), action.item());
    }

    private void cancelWeapon(Session owner) {
        val state = owner.weapon;
        if (state == null) return;
        state.stopWatching();
        state.pending = null;
        val previous = state.replaceCharge(null);
        if (previous != null) cancelAudience(previous, cancelCommand(previous));
    }

    private void cancelAudience(WeaponCharge previous, WeaponActionCommand cancel) {
        // The previous audience can still be in the old world or outside the current tracking radius.
        val broadcast = new WeaponBroadcast(cancel, null, null);
        previous.audience.forEach((id, ticket) -> {
            val viewer = sessions.get(id);
            if (viewer != null && ticket.revision.equals(viewer.revision)) dispatchWeapon(viewer, broadcast, ticket, null);
        });
        previous.audience.clear();
    }

    private void sendWeapon(Session owner, WeaponActionCommand action) {
        val actor = owner.player;
        val location = actor.getLocation();
        val origin = new WeaponOrigin(owner.revision, actor.getWorld().getUID(),
            location.getX(), location.getY(), location.getZ());
        val next = "charge".equals(action.phase()) ? new WeaponCharge(action) : null;
        val previous = owner.weapon.replaceCharge(next);
        val broadcast = new WeaponBroadcast(action, origin, previous == null ? null : cancelCommand(previous));
        includeWeaponViewer(owner, broadcast, previous, next);
        for (val tracked : actor.getTrackedPlayers()) {
            if (tracked == actor) continue;
            val viewer = currentSession(tracked);
            if (viewer != null) includeWeaponViewer(viewer, broadcast, previous, next);
        }
        // A release supersedes charge only for viewers who are still tracking this player.
        if (previous != null) cancelAudience(previous, broadcast.outside);
    }

    private void includeWeaponViewer(Session viewer, WeaponBroadcast broadcast,
                                     @Nullable WeaponCharge previous, @Nullable WeaponCharge next) {
        if (!WeaponAnimationCatalog.supportsActions(viewer.link, viewer.extraCapabilities)) return;
        val id = viewer.player.getUniqueId();
        val ticket = next == null ? null : new WeaponTicket(viewer.revision);
        if (ticket != null) next.audience.put(id, ticket);
        dispatchWeapon(viewer, broadcast, previous == null ? null : previous.audience.remove(id), ticket);
    }

    private void dispatchWeapon(Session viewer, WeaponBroadcast broadcast,
                                @Nullable WeaponTicket previous, @Nullable WeaponTicket next) {
        val player = viewer.player;
        if (!Bukkit.isOwnedByCurrentRegion(player)) {
            player.getScheduler().run(plugin, ignored -> dispatchWeapon(viewer, broadcast, previous, next), null);
            return;
        }
        if (currentSession(player) != viewer || !player.isOnline()
            || !WeaponAnimationCatalog.supportsActions(viewer.link, viewer.extraCapabilities)) return;
        val origin = broadcast.origin;
        boolean visible = false;
        if (origin != null) {
            val owner = sessions.get(broadcast.action.target());
            val pos = player.getLocation();
            visible = owner != null && origin.ownerRevision.equals(owner.revision)
                && origin.includes(player.getWorld().getUID(), pos.getX(), pos.getY(), pos.getZ());
        }
        val packet = broadcast.select(viewer.revision, visible, previous, next);
        if (packet == null) return;
        boolean sent = plugin.trySendPayload(player, "weapon-action", "effects",
            packet.writeTo(new NbtCompound().putString("revision", viewer.revision)));
        if (next != null && packet == broadcast.action) next.sent = sent;
    }

    public void weaponClick(@NonNull Player player, @NonNull String input) {
        if (catalog.weapons.starters().isEmpty()) return;
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player && session.catalog == catalog && session.link.ready()) {
            session.catalog.weapons.input(plugin, player, session.combo, input);
        }
    }

    public void input(@NonNull Player player, @NonNull String id, @NonNull NbtCompound data) {
        val session = sessions.get(player.getUniqueId());
        if (session == null || session.player != player || session.catalog != catalog || !session.link.ready()
            || !session.revision.equals(data.getString("revision", ""))) return;
        val binding = session.catalog.bindings.get(id);
        if (binding == null || !data.contains("down") || !KeyBindings.supported(session.catalog.keys.getCompound(id), session.link)) return;
        val down = data.getBoolean("down", false);
        if (!session.keys.accept(id, down, System.nanoTime(), binding.cooldown)) return;
        if (!down) {
            val pending = session.pending.remove(id);
            if (pending != null) {
                pending.cancel();
                if (binding.shortPress != null) execute(session, id, binding, "short", binding.shortPress);
            }
            execute(session, id, binding, "release", binding.release);
            return;
        }
        if (!execute(session, id, binding, "press", binding.press)) {
            session.keys.accept(id, false, 0, 0);
            return;
        }
        if (binding.shortPress == null && binding.longPress == null) return;
        val timer = player.getScheduler().runDelayed(plugin, task -> {
            if (!session.pending.remove(id, task) || sessions.get(player.getUniqueId()) != session
                || session.catalog != catalog) return;
            if (binding.longPress != null) execute(session, id, binding, "long", binding.longPress);
        }, null, binding.threshold);
        if (timer != null) session.pending.put(id, timer);
    }

    private boolean execute(@NonNull Session session, @NonNull String id, @NonNull Binding binding,
                            @NonNull String event, @NonNull Action action) {
        val player = session.player;
        if (session.catalog != catalog || sessions.get(player.getUniqueId()) != session) return false;
        val params = new HashMap<String, Object>();
        params.put("keyId", id);
        params.put("keyAction", event);
        params.put("effects", this);
        params.put("guiManager", actions);
        val context = ActionContext.builder().caster(player).params(params).global(new HashMap<>()).build();
        if (binding.condition != null && !binding.condition.easyCheck(context)) {
            plugin.recordEvent("key-denied:" + id);
            return false;
        }
        if (!new ClientKeyEvent(player, id, ClientKeyEvent.Phase.valueOf(event.toUpperCase(java.util.Locale.ROOT))).call()
            || currentSession(player) != session) return false;
        plugin.recordEvent("key:" + id + ":" + event);
        if (!session.catalog.weapons.starters().isEmpty()) {
            session.catalog.weapons.input(plugin, player, session.combo, "key:" + id + ":" + event);
            if (session.catalog != catalog || sessions.get(player.getUniqueId()) != session) return false;
        }
        action.eval(context);
        return session.catalog == catalog && sessions.get(player.getUniqueId()) == session;
    }

    public boolean event(@NonNull Player viewer, @NonNull String command) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog || !session.link.ready()
            || !session.link.supports(ClientCapabilities.EVENTS)) return false;
        val control = ClientEventCommand.parse(command);
        if (control == null || !"emit".equals(control.operation())
            && !EventCatalog.supports(session.catalog.events, control.name(), session.link)) return false;
        plugin.sendPayload(viewer, "client-event", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("command", command.trim()));
        return true;
    }

    /** One independent cast per instance ID. Never fall back to replacing a named effect on older clients. */
    public boolean playScene(@NonNull Player viewer, @NonNull String id, @NonNull ScenePlacement placement) {
        return control(viewer, "play-effect", id, placement.data());
    }

    public boolean stopScene(@NonNull Player viewer, @NonNull String id, @NonNull UUID instance) {
        return control(viewer, "stop-effect", id,
            new NbtCompound().putString("instance", instance.toString()));
    }

    private static boolean sceneAllowed(@NonNull Session session, @NonNull String id) {
        if (!session.scenePlacement || id.isBlank() || id.indexOf(' ') >= 0 || "*".equals(id)) return false;
        val preset = session.catalog.effects.getCompound(id);
        return preset != null && switch (preset.getString("type", "")) {
            case "model", "particle" -> true;
            case "camera", "sound", "trail", "shockwave", "gif", "screen", "environment",
                 "camera-impact", "animation-hold", "entity-glow" -> false;
            default -> preset.getBoolean("allow-placement", false);
        };
    }

    public boolean play(@NonNull Player viewer, @NonNull String id) {
        return control(viewer, "play-effect", id, new NbtCompound());
    }

    public boolean playAt(@NonNull Player viewer, @NonNull String id, double x, double y, double z) {
        return control(viewer, "play-effect", id, new NbtCompound().putDouble("x", x).putDouble("y", y).putDouble("z", z));
    }

    public boolean attach(@NonNull Player viewer, @NonNull String id, @NonNull UUID target) {
        return control(viewer, "play-effect", id, new NbtCompound().putString("target", target.toString()));
    }

    public boolean stop(@NonNull Player viewer, @NonNull String id) {
        return control(viewer, "stop-effect", id, new NbtCompound());
    }

    public boolean animate(@NonNull Player viewer, @NonNull String id, @NonNull String clip) {
        return control(viewer, "animate-model", id + " " + clip, new NbtCompound());
    }

    /** Only the viewer resolves the target and retains the recorded camera points. */
    public boolean camera(@NonNull Player viewer, @NonNull String command) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog || !session.link.ready()
            || !session.link.supports(ClientCapabilities.CAMERA)) return false;
        try {
            if (CameraCommand.parse(command) instanceof CameraCommand.Focus focus) {
                val preset = session.catalog.effects.getCompound(focus.preset());
                if (preset == null || !"camera".equals(preset.getString("type", ""))) return false;
            }
        } catch (IllegalArgumentException invalid) {
            return false;
        }
        plugin.sendPayload(viewer, "camera", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("command", command.trim()));
        return true;
    }

    /** Changes only the named viewer's presentation of a tracked entity. */
    public boolean model(@NonNull Player viewer, @NonNull UUID target, @NonNull String command) {
        return model(viewer, target, command, null);
    }

    boolean model(@NonNull Player viewer, @NonNull UUID target, @NonNull String command, @Nullable UUID owner) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog || !session.link.ready()
            || !session.link.supports(ClientCapabilities.ENTITY_MODEL)) return false;
        val parts = command.trim().split("\\s+");
        switch (parts[0]) {
            case "set" -> {
                if (parts.length != 2) return false;
                val preset = session.catalog.effects.getCompound(parts[1]);
                if (preset == null || !"model".equals(preset.getString("type", ""))) return false;
            }
            case "restore" -> { if (parts.length != 1) return false; }
            case "show", "hide" -> { if (parts.length != 2) return false; }
            case "animate" -> { if (parts.length > 2) return false; }
            case "emote", "flight" -> {
                if (!ClientCapabilities.supportsExtra(session.extraCapabilities, ClientCapabilities.PLAYER_CONTROLLERS)
                    || !PlayerControlCommand.valid(parts)) return false;
            }
            case "layer" -> { if (parts.length != 1 && parts.length != 3) return false; }
            case "layer-set", "layer-clear" -> {
                if (!session.link.supports(ClientCapabilities.ANIMATION_LAYERS) || LayerCommand.parse(parts) == null) return false;
            }
            default -> { return false; }
        }
        if (parts[0].equals("restore") && owner != null && !owner.equals(session.modelOwners.get(target))) return false;
        plugin.sendPayload(viewer, "entity-model", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("target", target.toString()).putString("command", command.trim()));
        if (parts[0].equals("set") && owner != null) session.modelOwners.put(target, owner);
        else if (parts[0].equals("set") || parts[0].equals("restore")) session.modelOwners.remove(target);
        return true;
    }

    void forgetModel(@NonNull Player viewer, @NonNull UUID target) {
        val session = sessions.get(viewer.getUniqueId());
        if (session != null && session.player == viewer) session.modelOwners.remove(target);
    }

    void restoreModels(@NonNull UUID owner) {
        for (val session : sessions.values()) {
            if (!session.modelOwners.containsValue(owner)) continue;
            session.player.getScheduler().run(plugin, task -> {
                if (sessions.get(session.player.getUniqueId()) != session) return;
                session.modelOwners.forEach((target, current) -> {
                    if (owner.equals(current)) model(session.player, target, "restore", owner);
                });
            }, null);
        }
    }

    public boolean costume(@NonNull Player viewer, @NonNull UUID target, @NonNull String command) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog
            || !session.catalog.items.acceptsCostume(session.link, session.extraCapabilities, command)) return false;
        plugin.sendPayload(viewer, "costume", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("target", target.toString()).putString("command", command.trim()));
        return true;
    }

    /** Shows a route only to the viewer. Arrival never executes privileged server logic. */
    public boolean navigate(@NonNull Player viewer, @NonNull String command) {
        return sendNavigation(viewer, command, null);
    }

    /**
     * Send a destination and a configured style ID on the viewer's owning thread.
     * A session without the style catalog receives the standard route. Unknown styles,
     * invalid destinations and unavailable sessions return false without changing the route.
     * True confirms dispatch only. Arrival remains client-side.
     * Use {@link #navigate(Player, String)} with "stop" to end either kind of route.
     */
    public boolean navigate(@NonNull Player viewer, @NonNull String command, @NonNull String style) {
        return sendNavigation(viewer, command, style);
    }

    private boolean sendNavigation(@NonNull Player viewer, @NonNull String command, @Nullable String style) {
        val session = currentSession(viewer);
        if (session == null || !session.link.ready() || !session.link.supports(ClientCapabilities.NAVIGATION)) return false;
        val data = session.catalog.navigations.command(session.revision, command, style, session.navigationStyles);
        if (data == null) return false;
        plugin.sendPayload(viewer, "navigate", "effects", data);
        return true;
    }

    public boolean block(@NonNull Player viewer, @NonNull String command) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog || !session.link.ready()
            || !session.link.supports(ClientCapabilities.ITEM_MODELS)) return false;
        val model = BlockModelCommand.parse(command);
        if (model == null || model.replace() && !session.link.supports(ClientCapabilities.BLOCK_REPLACEMENT)) return false;
        if (!"restore".equals(model.id())) {
            val preset = session.catalog.effects.getCompound(model.id());
            if (preset == null || !"model".equals(preset.getString("type", ""))) return false;
        }
        plugin.sendPayload(viewer, "block-model", "effects", new NbtCompound().putString("revision", session.revision)
            .putString("command", command.trim()));
        return true;
    }

    /**
     * Play a clip on an existing block presentation in the viewer's current world, on the viewer's owning thread.
     * A null clip restarts the preset's default. Names must be 1–128 characters without spaces or control characters.
     * Returns true only for an accepted send. The client checks the loaded block, current model and its resources.
     * This call never reads the target block or loads a chunk.
     */
    public boolean blockAnimation(@NonNull Player viewer, int x, int y, int z, @Nullable String clip) {
        return sendBlockAnimation(viewer, BlockAnimationCommand.of(x, y, z, clip));
    }

    private boolean sendBlockAnimation(@NonNull Player viewer, @Nullable BlockAnimationCommand command) {
        if (command == null || !Bukkit.isOwnedByCurrentRegion(viewer) || !viewer.isOnline()) return false;
        val session = currentSession(viewer);
        if (session == null || !session.link.ready() || !session.link.supports(ClientCapabilities.ITEM_MODELS)
            || !ClientCapabilities.supportsExtra(session.extraCapabilities, ClientCapabilities.BLOCK_ANIMATION)) return false;
        val world = viewer.getWorld();
        if (command.y() < world.getMinHeight() || command.y() >= world.getMaxHeight()) return false;
        plugin.sendPayload(viewer, "block-animation", "effects",
            command.data(world.getKey().toString()).putString("revision", session.revision));
        return true;
    }

    private boolean control(@NonNull Player viewer, @NonNull String kind, @NonNull String content, @NonNull NbtCompound data) {
        val session = sessions.get(viewer.getUniqueId());
        if (session == null || session.player != viewer || session.catalog != catalog || !session.link.ready()) return false;
        if (data.contains("instance") && !sceneAllowed(session, content)) return false;
        val split = content.trim().split(" ", 2);
        val id = split[0];
        if (!session.catalog.effects.contains(id) && !("stop-effect".equals(kind) && "*".equals(id))) return false;
        val environments = session.catalog.environments;
        if (environments.rules().containsKey(id)) {
            val type = session.catalog.effects.getCompound(id).getString("type", "");
            val gif = "gif".equals(type);
            val stop = "stop-effect".equals(kind);
            if (!stop) {
                val anchored = gif || "trail".equals(type) && data.contains("target");
                if (!"play-effect".equals(kind) || split.length != 1 || !data.values().isEmpty() && !anchored) return false;
            }
            if ((!stop || gif) && !environments.allows(id, session.link, session.extraCapabilities,
                rule -> rule.allows(viewer, actions))) return false;
        }
        if ("play-effect".equals(kind)) {
            val preset = session.catalog.effects.getCompound(id);
            if (preset.getBoolean("per-target", false) && !data.contains("instance")
                && (!session.scenePlacement || !data.contains("target"))) return false;
            switch (preset.getString("type", "")) {
                case "trail", "shockwave" -> { if (!session.link.supports(ClientCapabilities.WORLD_MOTION)) return false; }
            }
        }
        if (split.length == 2) data.putString("clip", split[1].trim());
        plugin.sendPayload(viewer, kind, id, data.putString("revision", session.revision));
        return true;
    }
}
