package pers.neige.engine;

import org.bukkit.event.player.PlayerRegisterChannelEvent;
import pers.neige.engine.platform.ServerAccess;

import pers.neige.engine.api.NeigeEngineApi;

import com.sun.net.httpserver.HttpExchange;
import com.sun.net.httpserver.HttpServer;
import com.germmc.mysqlsafermodified.utils.FoliaScheduler;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.net.InetAddress;
import java.net.InetSocketAddress;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import java.util.logging.Level;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.engine.manager.ServerVariables;
import pers.neige.engine.manager.GuiManager;
import pers.neige.engine.manager.PostManager;
import pers.neige.engine.migration.UpgradeCheck;
import pers.neige.engine.effect.block.CustomBlockManager;
import pers.neige.engine.effect.EffectManager;
import pers.neige.engine.effect.IntegrationManager;
import pers.neige.engine.region.RegionManager;
import pers.neige.engine.resource.ResourceCacheManager;
import pers.neige.engine.schedule.ScheduleManager;
import pers.neige.engine.storage.SlotStorage;
import pers.neige.engine.storage.SlotUserManager;
import org.bukkit.Bukkit;
import org.bukkit.command.Command;
import org.bukkit.command.CommandExecutor;
import org.bukkit.command.CommandSender;
import org.bukkit.entity.Player;
import org.bukkit.event.EventHandler;
import org.bukkit.event.Listener;
import org.bukkit.event.player.PlayerQuitEvent;
import org.bukkit.event.player.PlayerJoinEvent;
import org.bukkit.event.server.ServerLoadEvent;
import org.bukkit.inventory.Inventory;
import org.bukkit.inventory.ItemStack;
import org.bukkit.Material;
import net.kyori.adventure.text.Component;
import org.bukkit.plugin.java.JavaPlugin;
import org.bukkit.plugin.messaging.PluginMessageListener;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;

public final class NeigeEnginePlugin extends JavaPlugin implements Listener, PluginMessageListener, CommandExecutor {
    private static final long PAYLOAD_RETRY_DELAY_TICKS = 20L;
    private static final int OPEN_RETRY_COUNT = 1;
    private static final int CLOSE_RETRY_COUNT = 0;
    @Getter
    @Nullable
    private static NeigeEnginePlugin instance;
    @Getter
    @Nullable
    private static String tablePrefix;
    public static final @NonNull String CHANNEL = "neigeengine:main";
    static final @NonNull String ACTION_CHANNEL = "neigeengine:action";
    private static final @NonNull String LOOPBACK = "127.0.0.1";
    private static final @NonNull Pattern STRING_FIELD = Pattern.compile("\\\"([A-Za-z0-9_-]+)\\\"\\s*:\\s*\\\"((?:\\\\.|[^\\\"\\\\])*)\\\"");
    private final @NonNull ArrayDeque<String> events = new ArrayDeque<>();
    private final @NonNull Map<UUID, String> latestGuiSessions = new ConcurrentHashMap<>();
    private final @NonNull Map<UUID, Map<String, String>> latestOverlaySessions = new ConcurrentHashMap<>();
    private final @NonNull Map<UUID, Map<String, String>> acknowledgedPayloads = new ConcurrentHashMap<>();
    private final @NonNull Map<UUID, Long> updateSequences = new ConcurrentHashMap<>();
    private final @NonNull Map<UUID, Player> activePlayers = new ConcurrentHashMap<>();
    private final @NonNull Map<UUID, Player> waitingForChannel = new ConcurrentHashMap<>();
    @Getter
    @Nullable private GuiActionManager actions;
    @Nullable private ServerVariables variables;
    @Getter
    @Nullable private GuiManager guiManager;
    @Getter
    @Nullable private PostManager postManager;
    @Getter
    @Nullable private ResourceCacheManager resources;
    @Getter
    @Nullable private EffectManager effects;
    @Nullable private CustomBlockManager customBlocks;
    @Getter
    private final @NonNull NeigeEngineApi api = new NeigeEngineApi(this);
    @Getter
    @Nullable private IntegrationManager integrations;
    @Getter
    @Nullable private RegionManager regions;
    @Getter
    @Nullable private ScheduleManager schedulers;
    @Nullable private HttpServer httpServer;
    @Nullable private java.util.concurrent.ExecutorService httpExecutor;
    private @Nullable Runnable upgradeNotice;
    private @Nullable AutoCloseable metrics;
    private int controlPort;

    @Override
    public void onEnable() {
        instance = this;
        upgradeNotice = UpgradeCheck.prepare(getDataFolder().toPath(), getPluginMeta().getVersion(), getLogger());
        saveDefaultConfig();
        tablePrefix = getConfig().getString("prefix", "neigeengine");
        if (!tablePrefix.matches("[a-z0-9_]+")) {
            getLogger().severe("配置 prefix 只能包含小写字母、数字和下划线");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        if (com.germmc.mysqlsafermodified.MySQLSaferModified.INSTANCE == null
            || !com.germmc.mysqlsafermodified.MySQLSaferModified.INSTANCE.isDatabaseReady()) {
            getLogger().severe("MySQLSaferModified 尚未准备好，NeigeEngine 不会启用");
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        SlotStorage.initInstance();
        SlotUserManager.INSTANCE.register();
        ConfigFolder.installGuiExamples(getDataFolder().toPath(), path -> saveResource(path, false));
        actions = new GuiActionManager(this);
        actions.loadJSLib();
        variables = new ServerVariables(actions);
        effects = new EffectManager(this, actions);
        customBlocks = new CustomBlockManager(this, actions);
        integrations = new IntegrationManager(this, actions, effects);
        regions = new RegionManager(this, actions);
        schedulers = new ScheduleManager(this, actions);
        postManager = new PostManager(this, actions);
        guiManager = new GuiManager(this, actions);
        resources = new ResourceCacheManager(this);
        if (!reloadResources(true)) {
            getLogger().severe("尚未加载界面与特效配置，请修正上述问题后执行 /neigeengine reload。");
        }
        getServer().getPluginManager().registerEvents(this, this);
        getServer().getMessenger().registerOutgoingPluginChannel(this, CHANNEL);
        getServer().getMessenger().registerIncomingPluginChannel(this, ACTION_CHANNEL, this);
        getCommand("neigeengine").setExecutor(this);
        try {
            startHttpServer();
        } catch (IOException error) {
            getLogger().log(Level.SEVERE, "Unable to start the NeigeEngine control server", error);
            getServer().getPluginManager().disablePlugin(this);
            return;
        }
        metrics = EngineMetrics.start(this);
        recordEvent("engine-ready");
        if (httpServer != null) getLogger().info("NeigeEngine listening on " + LOOPBACK + ":" + controlPort);
    }

    @EventHandler
    public void onServerLoad(@NonNull ServerLoadEvent event) {
        schedulers.start();
        val notice = upgradeNotice;
        if (notice == null) return;
        upgradeNotice = null;
        // Paper drains the first scheduled tick before printing its startup completion line.
        getServer().getGlobalRegionScheduler().runDelayed(this, task -> notice.run(), 2L);
    }

    @Override
    public void onDisable() {
        if (metrics != null) {
            try {
                metrics.close();
            } catch (Exception error) {
                getLogger().log(Level.WARNING, "关闭 NeigeEngine bStats 统计失败", error);
            }
            metrics = null;
        }
        if (customBlocks != null) {
            customBlocks.close();
            customBlocks = null;
        }
        if (guiManager != null) guiManager.stopSessionWrites();
        if (schedulers != null) schedulers.close();
        if (variables != null) variables.close();
        if (regions != null) regions.clear();
        if (integrations != null) {
            integrations.close();
            integrations = null;
        }
        if (SlotStorage.INSTANCE != null) {
            try {
                SlotStorage.INSTANCE.saveUsers(SlotUserManager.INSTANCE.values());
            } catch (Throwable error) {
                getLogger().log(Level.WARNING, "关闭时保存 NeigeEngine 槽位失败", error);
            }
        }
        SlotUserManager.INSTANCE.unregister();
        SlotUserManager.INSTANCE.clear();
        if (httpServer != null) {
            httpServer.stop(0);
            httpServer = null;
        }
        if (httpExecutor != null) {
            httpExecutor.shutdownNow();
            httpExecutor = null;
        }
        getServer().getMessenger().unregisterIncomingPluginChannel(this, ACTION_CHANNEL, this);
        getServer().getMessenger().unregisterOutgoingPluginChannel(this, CHANNEL);
    }

    @EventHandler
    public void onPlayerQuit(@NonNull PlayerQuitEvent event) {
        val player = event.getPlayer();
        waitingForChannel.remove(player.getUniqueId(), player);
        regions.quit(player);
        effects.quit(player);
        val uniqueId = player.getUniqueId();
        // A backend reconnect can deliver the old quit event after the new
        // PlayerJoinEvent. Defer cleanup until the connection state settles.
        recordEvent("player-quit-deferred:" + player.getName());
        FoliaScheduler.runAsyncLater(this, () -> {
            val active = activePlayers.get(uniqueId);
            if (active != null && active != player) {
                recordEvent("player-quit-retained:" + player.getName());
                return;
            }
            val current = Bukkit.getPlayer(uniqueId);
            if (current != null && current.isOnline()) {
                recordEvent("player-quit-retained:" + player.getName());
                return;
            }
            activePlayers.remove(uniqueId);
            latestGuiSessions.remove(uniqueId);
            latestOverlaySessions.remove(uniqueId);
            acknowledgedPayloads.remove(uniqueId);
            updateSequences.remove(uniqueId);
            guiManager.closeOnQuit(player);
            recordEvent("player-quit-cleaned:" + player.getName());
        }, 5L);
    }

    @EventHandler
    public void onPlayerJoin(@NonNull PlayerJoinEvent event) {
        val player = event.getPlayer();
        val old = activePlayers.put(player.getUniqueId(), player);
        if (old != null && old != player) guiManager.closeOnQuit(old);
        recordEvent("player-join:" + player.getName());
        regions.join(player);
        // Paper 1.20.1 silently drops plugin messages until Forge registers the channel.
        if (ServerAccess.WAIT_FOR_CHANNEL && !player.getListeningPluginChannels().contains(CHANNEL)) {
            waitingForChannel.put(player.getUniqueId(), player);
            return;
        }
        syncClient(player);
    }

    @EventHandler
    public void onRegisterChannel(@NonNull PlayerRegisterChannelEvent event) {
        if (!ServerAccess.WAIT_FOR_CHANNEL || !CHANNEL.equals(event.getChannel())) return;
        val player = event.getPlayer();
        if (waitingForChannel.remove(player.getUniqueId(), player) && activePlayers.get(player.getUniqueId()) == player) {
            syncClient(player);
        }
    }

    private void syncClient(@NonNull Player player) {
        FoliaScheduler.runEntity(this, player, () -> effects.sync(player),
            () -> recordEvent("effect-data-retired:" + player.getName()));
        FoliaScheduler.runEntity(this, player, () -> guiManager.sendTooltipData(player),
            () -> recordEvent("tooltip-data-retired:" + player.getName()));
        FoliaScheduler.runEntity(this, player, () -> guiManager.sendInterfaceData(player),
            () -> recordEvent("interface-data-retired:" + player.getName()));
        FoliaScheduler.runEntity(this, player, () -> resources.sendManifest(player),
            () -> recordEvent("resource-manifest-retired:" + player.getName()));
    }

    @Override
    public void onPluginMessageReceived(@NonNull String channel, @NonNull Player player, @NonNull byte[] message) {
        if (!ACTION_CHANNEL.equals(channel)) return;
        try {
            val payload = GuiPacket.decode(message);
            if ("voice".equals(payload.kind())) {
                effects.voice(player, payload);
                return;
            }
            if ("block-dig".equals(payload.kind())) {
                // Both servers dispatch on the player thread. A proxy may already have delayed HOLD past START.
                effects.blockDig(player, payload);
                return;
            }
            val data = payload.tag();
            if ("client-report".equals(payload.kind())) {
                FoliaScheduler.runEntity(this, player, () -> effects.report(player, data),
                    () -> recordEvent("client-report-retired:" + player.getName()));
                return;
            }
            if ("map-align".equals(payload.kind())) {
                FoliaScheduler.runEntity(this, player, () -> effects.alignReply(player, payload.guiId(), data),
                    () -> recordEvent("map-align-retired:" + player.getName()));
                return;
            }
            if ("key-input".equals(payload.kind())) {
                FoliaScheduler.runEntity(this, player, () -> effects.input(player, payload.guiId(), data),
                    () -> recordEvent("key-retired:" + player.getName()));
                return;
            }
            if ("gui-cached".equals(payload.kind())) {
                guiManager.confirmTemplates(player, data);
                return;
            }
            if ("resource-request".equals(payload.kind())) {
                FoliaScheduler.runAsync(this, () -> resources.handleRequest(player, data));
                return;
            }
            if ("resource-refresh".equals(payload.kind())) {
                resources.sendManifest(player);
                return;
            }
            if ("ack".equals(payload.kind())) {
                val payloadKind = data.getString("payload-kind", "");
                val session = data.getString("session", "");
                recordEvent("payload-ack-received:" + payloadKind + ":" + payload.guiId()
                    + ":" + sessionHash(session));
                if ("open".equals(payloadKind) || "hud-open".equals(payloadKind)
                    || "world-open".equals(payloadKind) || "close".equals(payloadKind)
                    || "overlay-close".equals(payloadKind)) {
                    val key = payloadKind + ":" + payload.guiId();
                    acknowledgedPayloads.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>())
                        .put(key, session);
                    recordEvent("payload-ack:" + payloadKind + ":" + payload.guiId() + ":" + sessionHash(session));
                }
                return;
            }
            if ("post".equals(payload.kind())) {
                FoliaScheduler.runEntity(this, player, () -> postManager.handle(player, data),
                    () -> recordEvent("post-retired:" + player.getName()));
                return;
            }
            if (!"action".equals(payload.kind())) return;
            recordEvent("client-action-received:" + payload.guiId() + ":"
                + data.getString("component", "") + ":" + data.getString("action", "")
                + ":" + sessionHash(data.getString("session", "")));
            FoliaScheduler.runEntity(this, player,
                () -> guiManager.handleClientAction(player, payload.guiId(), data),
                () -> recordEvent("client-action-retired:" + player.getName()));
        } catch (Throwable error) {
            getLogger().log(Level.WARNING, "Unable to decode client GUI payload", error);
        }
    }

    public void sendPayload(@NonNull Player player, @NonNull String type, @NonNull String guiId,
                            @NonNull NbtCompound data) {
        trySendPayload(player, type, guiId, data);
    }

    /** Reports encoding and dispatch only. This is not a client acknowledgement. */
    @ApiStatus.Internal
    public boolean trySendPayload(@NonNull Player player, @NonNull String type, @NonNull String guiId,
                                  @NonNull NbtCompound data) {
        if ("update".equals(type) || "overlay-update".equals(type)) {
            long sequence = updateSequences.merge(player.getUniqueId(), 1L, Long::sum);
            data.putLong("update-sequence", sequence);
            recordEvent("payload-send:" + type + ":" + guiId + ":" + sessionHash(data.getString("session", ""))
                + ":u=" + sequence);
        } else {
            recordEvent("payload-send:" + type + ":" + guiId + ":" + sessionHash(data.getString("session", "")));
        }
        final byte[] packet;
        try {
            packet = GuiPacket.of(type, guiId, data).encode();
            if (packet.length > 1024 * 1024) throw new IOException("Engine payload exceeds 1 MiB");
        } catch (IOException error) {
            getLogger().log(Level.WARNING, "Unable to encode GUI payload", error);
            return false;
        }
        recordEvent("payload-bytes:" + type + ":" + packet.length);
        val session = data.getString("session", "");
        if (("open".equals(type) || "hud-open".equals(type) || "world-open".equals(type)
            || "close".equals(type) || "overlay-close".equals(type)) && !session.isBlank()) {
            acknowledgedPayloads.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>())
                .remove(type + ":" + guiId);
        }
        if ("open".equals(type) && !session.isBlank()) {
            latestGuiSessions.put(player.getUniqueId(), session);
        } else if (("hud-open".equals(type) || "world-open".equals(type)) && !session.isBlank()) {
            latestOverlaySessions.computeIfAbsent(player.getUniqueId(), ignored -> new ConcurrentHashMap<>())
                .put(guiId, session);
        } else if ("close".equals(type) && !session.isBlank()) {
            latestGuiSessions.remove(player.getUniqueId(), session);
        } else if ("overlay-close".equals(type) && !session.isBlank()) {
            Map<String, String> latest = latestOverlaySessions.get(player.getUniqueId());
            if (latest != null) {
                latest.remove(guiId, session);
                if (latest.isEmpty()) latestOverlaySessions.remove(player.getUniqueId(), latest);
            }
        }
        sendPayloadPacket(player, packet);
        if (("open".equals(type) || "hud-open".equals(type) || "world-open".equals(type))
            && shouldRetryOpen(player, type, guiId, data)) {
            // Registered Velocity channels already provide reliable TCP
            // delivery. Keep one delayed recovery send for a transient
            // backend transition; repeated retries can build a stale queue
            // and delay later HUD or close packets.
            scheduleOpenRetry(player, type, guiId, data, OPEN_RETRY_COUNT);
        }
        if (("close".equals(type) || "overlay-close".equals(type)) && shouldRetryClose(player, type, guiId, data)) {
            scheduleCloseRetry(player, packet, type, guiId, data, CLOSE_RETRY_COUNT);
        }
        return true;
    }

    private boolean sendPayloadPacket(@NonNull Player player, @NonNull byte[] packet) {
        if (!FoliaScheduler.isAsyncContext()) {
            sendPayloadPacketNow(player, packet);
            return false;
        }
        FoliaScheduler.runEntity(this, player,
            () -> sendPayloadPacketNow(player, packet),
            () -> { });
        return true;
    }

    private void sendPayloadPacketNow(@NonNull Player player, @NonNull byte[] packet) {
        recordEvent("payload-send-now:" + player.getName() + ":main="
            + player.getListeningPluginChannels().contains(CHANNEL) + ":bytes=" + packet.length);
        ServerAccess.send(this, player, packet);
    }

    private void scheduleCloseRetry(@NonNull Player player, @NonNull byte[] packet, @NonNull String type,
                                    @NonNull String guiId, @NonNull NbtCompound data, int remaining) {
        if (remaining <= 0) return;
        FoliaScheduler.runAsyncLater(this, () -> FoliaScheduler.runEntity(this, player,
            () -> {
                if (!shouldRetryClose(player, type, guiId, data)) return;
                sendPayloadPacketNow(player, packet);
                recordEvent("payload-retry:" + type + ":" + guiId + ":" + sessionHash(data.getString("session", "")));
                scheduleCloseRetry(player, packet, type, guiId, data, remaining - 1);
            },
            () -> { }), PAYLOAD_RETRY_DELAY_TICKS);
    }

    private void scheduleOpenRetry(@NonNull Player player, @NonNull String type,
                                   @NonNull String guiId, @NonNull NbtCompound data, int remaining) {
        if (remaining <= 0) return;
        // Give the proxy/backend connection time to flush the initial custom
        // payload before retrying. ACK delivery can cross the proxy after a few
        // ticks, so retries must be sparse and strictly bounded.
        FoliaScheduler.runAsyncLater(this, () -> FoliaScheduler.runEntity(this, player,
            () -> {
                if (!shouldRetryOpen(player, type, guiId, data)) return;
                val current = guiManager.retryOpen(player, guiId, data);
                if (current == null) return;
                try {
                    sendPayloadPacketNow(player, GuiPacket.of(type, guiId, current).encode());
                } catch (IOException error) {
                    getLogger().log(Level.WARNING, "Unable to encode GUI retry", error);
                    return;
                }
                recordEvent("payload-retry:" + type + ":" + guiId + ":" + sessionHash(data.getString("session", "")));
                scheduleOpenRetry(player, type, guiId, data, remaining - 1);
            },
            () -> { }), PAYLOAD_RETRY_DELAY_TICKS);
    }

    private boolean shouldRetryOpen(@NonNull Player player, @NonNull String type, @NonNull String guiId,
                                    @NonNull NbtCompound data) {
        val sessionId = data.getString("session", "");
        if (sessionId.isBlank()) return true;
        if ("open".equals(type)) {
            if (!sessionId.equals(latestGuiSessions.get(player.getUniqueId()))) return false;
        } else {
            val latest = latestOverlaySessions.get(player.getUniqueId());
            if (latest == null || !sessionId.equals(latest.get(guiId))) return false;
        }
        val acknowledged = acknowledgedPayloads.get(player.getUniqueId());
        return acknowledged == null || !sessionId.equals(acknowledged.get(type + ":" + guiId));
    }

    private boolean shouldRetryClose(@NonNull Player player, @NonNull String type, @NonNull String guiId,
                                     @NonNull NbtCompound data) {
        val sessionId = data.getString("session", "");
        if (sessionId.isBlank()) return true;
        val acknowledged = acknowledgedPayloads.get(player.getUniqueId());
        return acknowledged == null || !sessionId.equals(acknowledged.get(type + ":" + guiId));
    }

    private static @NonNull String sessionHash(@Nullable String session) {
        return session == null || session.isBlank() ? "" : Integer.toHexString(session.hashCode());
    }

    @Nullable
    public GuiManager guiManager() { return guiManager; }

    @Nullable
    public ResourceCacheManager resourceCache() { return resources; }

    @Nullable
    public PostManager postManager() { return postManager; }

    public void recordEvent(@NonNull String event) {
        synchronized (events) {
            while (events.size() >= 2048) events.removeFirst();
            events.addLast(event);
        }
    }

    /** Experimental block identities. Available only while the service is enabled. */
    @ApiStatus.Experimental
    public @Nullable CustomBlockManager getCustomBlocks() {
        return customBlocks;
    }

    private synchronized boolean reloadResources(boolean reloadDefinitions) {
        reloadConfig();
        if (reloadDefinitions) {
            try {
                ConfigFolder.installAll(getDataFolder().toPath(), getLogger());
            } catch (IOException error) {
                getLogger().warning("初始化配置目录失败，保留原配置。" + error.getMessage());
                return false;
            }
            val gui = guiManager.prepareDefinitions();
            if (gui == null) return false;
            val catalog = effects.prepareReload(gui.named(), gui.namedEntities());
            val timers = schedulers.prepareReload();
            if (catalog == null || timers == null) return false;
            val areas = regions.prepareReload(timers);
            if (areas == null || !variables.reload()) return false;
            // Syncing a new catalog immediately reads the active resource fingerprint.
            resources.reload();
            gui.run();
            catalog.run();
            schedulers.install(timers);
            areas.run();
        } else {
            resources.reload();
        }
        for (val target : Bukkit.getOnlinePlayers()) {
            FoliaScheduler.runEntity(this, target, () -> resources.sendManifest(target),
                () -> recordEvent("resource-manifest-retired:" + target.getName()));
        }
        return true;
    }

    @Override
    public boolean onCommand(@NonNull CommandSender sender, @NonNull Command command, @NonNull String label,
                             @NonNull String[] args) {
        if (args.length == 0 || "reload".equalsIgnoreCase(args[0])) {
            sender.sendMessage(reloadResources(true) ? "NeigeEngine reloaded" : "界面、客户端策略、按键、区域、自定义方块或特效配置错误，保留原配置，请查看后台日志");
            return true;
        }
        if ("resources".equalsIgnoreCase(args[0]) && args.length > 1 && "reload".equalsIgnoreCase(args[1])) {
            reloadResources(false);
            sender.sendMessage("NeigeEngine resources reloaded");
            return true;
        }
        if (!(sender instanceof Player player)) {
            sender.sendMessage("This command requires a player for open");
            return true;
        }
        if ("map".equalsIgnoreCase(args[0]) && args.length == 3 && "align".equalsIgnoreCase(args[1])) {
            FoliaScheduler.runEntity(this, player, () -> effects.align(player, args[2]), () -> {});
            return true;
        }
        if ("open".equalsIgnoreCase(args[0])) {
            guiManager.open(player, args.length > 1 ? args[1] : "agent-test");
            return true;
        }
        sender.sendMessage("Usage: /neigeengine <open <gui-id>|reload|resources reload|map align <id>>");
        return true;
    }

    private void startHttpServer() throws IOException {
        int configuredPort = getConfig().getInt("control-port", -1);
        if (configuredPort < 0) return;
        controlPort = configuredPort > 0 ? configuredPort : Math.max(1024, Bukkit.getPort() + 1100);
        httpServer = HttpServer.create(new InetSocketAddress(InetAddress.getByName(LOOPBACK), controlPort), 0);
        httpServer.createContext("/health", this::handleHealth);
        httpServer.createContext("/state", this::handleState);
        httpServer.createContext("/events", this::handleEvents);
        httpServer.createContext("/events/clear", this::handleClearEvents);
        httpServer.createContext("/fixture", this::handleFixture);
        httpExecutor = Executors.newCachedThreadPool();
        httpServer.setExecutor(httpExecutor);
        httpServer.start();
        Path portFile = getDataFolder().toPath().resolve("engine-port.txt");
        Files.createDirectories(portFile.getParent());
        Files.writeString(portFile, Integer.toString(controlPort), StandardCharsets.UTF_8);
    }

    private void handleHealth(@NonNull HttpExchange exchange) throws IOException {
        if (!isMethod(exchange, "GET")) return;
        respondJson(exchange, 200, "{\"ok\":true,\"service\":\"NeigeEngine\",\"port\":" + controlPort + "}");
    }

    private void handleState(@NonNull HttpExchange exchange) throws IOException {
        if (!isMethod(exchange, "GET")) return;
        boolean mysqlStarted = com.germmc.mysqlsafermodified.MySQLSaferModified.INSTANCE != null
            && com.germmc.mysqlsafermodified.MySQLSaferModified.isStarted();
        val player = Bukkit.getPlayerExact("AgentTest");
        val link = player == null ? null : effects.link(player);
        val extra = link != null && link.ready() ? effects.extraCapabilities(player) : 0;
        respondJson(exchange, 200, "{\"ready\":true,\"engine-version\":\"" + jsonEscape(getPluginMeta().getVersion()) + "\",\"server-port\":"
            + Bukkit.getPort() + ",\"mysql-safer-started\":" + mysqlStarted
            + ",\"player-online\":" + (player != null)
            + ",\"voice\":" + effects.voiceState(player)
            + ",\"client-link\":" + (link == null ? "{}" : "{\"status\":\"" + jsonEscape(link.status())
                + "\",\"version\":\"" + jsonEscape(link.clientVersion()) + "\",\"resource-version\":" + link.resourceVersion()
                + ",\"capabilities\":" + link.capabilities() + ",\"capabilities-extra\":" + extra + "}")
            + ",\"player-entity-id\":" + playerEntityId("AgentTest")
            + ",\"gui\":" + guiManager.stateJson("AgentTest")
            + ",\"overlays\":" + guiManager.overlaysStateJson("AgentTest")
            + ",\"tooltips\":" + guiManager.tooltipStateJson()
            + ",\"interfaces\":" + guiManager.interfaceStateJson()
            + ",\"resources\":" + resources.stateJson() + "}");
    }

    private void handleEvents(@NonNull HttpExchange exchange) throws IOException {
        if (!isMethod(exchange, "GET")) return;
        @NonNull List<String> snapshot;
        synchronized (events) { snapshot = new ArrayList<>(events); }
        StringBuilder result = new StringBuilder("{\"events\":[");
        for (int index = 0; index < snapshot.size(); index++) {
            if (index > 0) result.append(',');
            result.append('"').append(jsonEscape(snapshot.get(index))).append('"');
        }
        respondJson(exchange, 200, result.append("]}").toString());
    }

    private void handleClearEvents(@NonNull HttpExchange exchange) throws IOException {
        if (!isMethod(exchange, "POST")) return;
        synchronized (events) { events.clear(); }
        respondJson(exchange, 200, "{\"cleared\":true}");
    }

    private void handleFixture(@NonNull HttpExchange exchange) throws IOException {
        if (!isMethod(exchange, "POST")) return;
        val body = readBody(exchange);
        val operation = stringField(body, "operation");
        var playerName = stringField(body, "player");
        if (playerName.isEmpty()) playerName = "AgentTest";
        try {
            val finalPlayerName = playerName;
            Object result = switch (operation) {
                case "open" -> onPlayer(finalPlayerName, () -> {
                    val id = stringField(body, "gui");
                    guiManager.open(Bukkit.getPlayerExact(finalPlayerName), id.isEmpty() ? "agent-test" : id);
                    return true;
                });
                case "close" -> onPlayer(finalPlayerName, () -> {
                    guiManager.close(Bukkit.getPlayerExact(finalPlayerName), "fixture");
                    return true;
                });
                case "open-chest" -> onPlayer(finalPlayerName, () -> {
                    val player = Bukkit.getPlayerExact(finalPlayerName);
                    val inventory = Bukkit.createInventory(null, 27, Component.text("Agent Engine Chest"));
                    inventory.setItem(0, new ItemStack(Material.DIAMOND, 2));
                    player.openInventory(inventory);
                    return true;
                });
                // PAPI expansion registration fires synchronous Bukkit events. HTTP runs off tick.
                case "reload" -> CompletableFuture.supplyAsync(() -> reloadResources(true),
                    task -> Bukkit.getGlobalRegionScheduler().execute(this, task)).get(10, TimeUnit.SECONDS);
                case "client-policy" -> onPlayer(finalPlayerName, () -> {
                    val mode = stringField(body, "mode");
                    if (!"old-mod".equals(mode) && !"old-pack".equals(mode)) {
                        throw new IllegalArgumentException("Unknown test client policy");
                    }
                    reloadConfig();
                    if ("old-mod".equals(mode)) getConfig().set("client.minimum-version", "999.0.0");
                    else getConfig().set("client.minimum-resource-version", Integer.MAX_VALUE);
                    return effects.reload();
                });
                case "resource-policy" -> onPlayer(finalPlayerName, () -> {
                    // These two fixture modes only affect the running test copy until reload.
                    val mode = stringField(body, "mode");
                    if (!"limited".equals(mode) && !"manual".equals(mode)) {
                        throw new IllegalArgumentException("Unknown test resource policy");
                    }
                    getConfig().set("resources.auto-sync", "limited".equals(mode));
                    getConfig().set("resources.auto-max-bytes", 1L);
                    resources.reload();
                    resources.sendManifest(Bukkit.getPlayerExact(finalPlayerName));
                    return true;
                });
                case "resource-push" -> onPlayer(finalPlayerName, () -> {
                    resources.push(Bukkit.getPlayerExact(finalPlayerName), stringField(body, "path"));
                    return true;
                });
                case "set-variable" -> onPlayer(finalPlayerName, () -> {
                    guiManager.setVariable(Bukkit.getPlayerExact(finalPlayerName), stringField(body, "key"), stringField(body, "value"));
                    return true;
                });
                case "open-hud", "open-world" -> onPlayer(finalPlayerName, () -> {
                    val player = Bukkit.getPlayerExact(finalPlayerName);
                    val type = operation.substring("open-".length());
                    var definition = stringField(body, "gui");
                    if (definition.isEmpty()) definition = "overlay-test";
                    var overlayId = stringField(body, "overlay-id");
                    if (overlayId.isEmpty()) overlayId = type + "-test";
                    val origin = player.getLocation();
                    val direction = origin.getDirection().normalize();
                    val entityId = integerField(body, "entity-id", -1);
                    val distance = Math.max(0.1D, decimalField(body, "distance", 3.0D));
                    val worldX = decimalField(body, "world-x", origin.getX() + direction.getX() * distance);
                    val worldY = decimalField(body, "world-y", origin.getY() + 1.5D);
                    val worldZ = decimalField(body, "world-z", origin.getZ() + direction.getZ() * distance);
                    val offsetX = decimalField(body, "offset-x", 0.0D);
                    val offsetY = decimalField(body, "offset-y", 0.0D);
                    val offsetZ = decimalField(body, "offset-z", 0.0D);
                    val duration = longField(body, "duration-ticks", 0L);
                    val distanceScale = booleanField(body, "distance-scale", false);
                    val scaleReferenceDistance = Math.max(0.001D,
                        decimalField(body, "distance-scale-reference-distance", 1.0D));
                    val scaleMinDistance = Math.max(scaleReferenceDistance,
                        decimalField(body, "distance-scale-min-distance", 5.0D));
                    val throughWorld = booleanField(body, "through-world", true);
                    var binding = stringField(body, "binding");
                    if (binding.isEmpty()) binding = entityId >= 0 ? "entity" : "location";
                    var offsetMode = stringField(body, "offset-mode");
                    if (offsetMode.isEmpty()) offsetMode = "absolute";
                    var orientation = stringField(body, "orientation");
                    if (orientation.isEmpty()) orientation = "face-player";
                    val fixedYaw = decimalField(body, "fixed-yaw", 0.0D);
                    val fixedPitch = decimalField(body, "fixed-pitch", 0.0D);
                    guiManager.openOverlay(player, definition, type, overlayId, entityId, worldX, worldY, worldZ,
                        offsetX, offsetY, offsetZ, duration, distanceScale, scaleReferenceDistance,
                        scaleMinDistance, throughWorld, binding, offsetMode, orientation, fixedYaw, fixedPitch);
                    return true;
                });
                case "set-overlay-variable" -> onPlayer(finalPlayerName, () -> {
                    guiManager.setOverlayVariable(Bukkit.getPlayerExact(finalPlayerName),
                        stringField(body, "overlay-id"), stringField(body, "key"), stringField(body, "value"));
                    return true;
                });
                case "close-overlay" -> onPlayer(finalPlayerName, () -> {
                    guiManager.closeOverlay(Bukkit.getPlayerExact(finalPlayerName), stringField(body, "overlay-id"), "fixture");
                    return true;
                });
                case "set-slot" -> onPlayer(finalPlayerName, () -> {
                    guiManager.setSlot(
                        Bukkit.getPlayerExact(finalPlayerName),
                        stringField(body, "container"),
                        Integer.parseInt(stringField(body, "slot")),
                        stringField(body, "item"),
                        Integer.parseInt(stringField(body, "amount"))
                    );
                    return true;
                });
                case "set-player-slot" -> onPlayer(finalPlayerName, () -> {
                    guiManager.setPlayerSlot(
                        Bukkit.getPlayerExact(finalPlayerName),
                        stringField(body, "slot"),
                        stringField(body, "item"),
                        Integer.parseInt(stringField(body, "amount"))
                    );
                    return true;
                });
                case "match-item-condition" -> onPlayer(finalPlayerName, () -> {
                    val conditions = guiManager.itemConditions();
                    val item = Bukkit.getPlayerExact(finalPlayerName).getInventory().getItemInMainHand();
                    val rule = stringField(body, "rule");
                    val id = stringField(body, "id");
                    if (id.isBlank()) return !rule.isBlank() && conditions.matches(rule, item);
                    val condition = conditions.get(id);
                    return condition != null && conditions.matches(condition, item)
                        && conditions.matches(rule, item);
                });
                case "clear-slot" -> onPlayer(finalPlayerName, () -> {
                    guiManager.setSlot(
                        Bukkit.getPlayerExact(finalPlayerName),
                        stringField(body, "container"),
                        Integer.parseInt(stringField(body, "slot")),
                        "",
                        0
                    );
                    return true;
                });
                case "slot-state" -> onPlayer(finalPlayerName, () -> guiManager.slotStateJson(
                    Bukkit.getPlayerExact(finalPlayerName), stringField(body, "container")
                ));
                default -> throw new IllegalArgumentException("Unknown fixture operation: " + operation);
            };
            respondJson(exchange, 200, "{\"ok\":true,\"operation\":\"" + jsonEscape(operation)
                + "\",\"result\":\"" + jsonEscape(String.valueOf(result)) + "\"}");
        } catch (Throwable error) {
            respondJson(exchange, 500, errorJson(error));
        }
    }

    @Nullable
    private <T> T onPlayer(@NonNull String playerName, @NonNull Supplier<T> operation) throws Exception {
        val player = Bukkit.getPlayerExact(playerName);
        if (player == null) throw new IllegalArgumentException("Player is not online: " + playerName);
        val result = new CompletableFuture<T>();
        FoliaScheduler.runEntity(this, player, () -> {
            try { result.complete(operation.get()); }
            catch (Throwable error) { result.completeExceptionally(error); }
        }, () -> result.completeExceptionally(new IllegalStateException("player scheduler retired")));
        return result.get(10, TimeUnit.SECONDS);
    }

    @NonNull
    static String stringField(@Nullable String json, @NonNull String key) {
        Matcher matcher = STRING_FIELD.matcher(json == null ? "" : json);
        while (matcher.find()) {
            if (matcher.group(1).equals(key)) return unescape(matcher.group(2));
        }
        return "";
    }

    private static int integerField(@Nullable String json, @NonNull String key, int fallback) {
        val value = stringField(json, key);
        try { return value.isEmpty() ? fallback : Integer.parseInt(value); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static long longField(@Nullable String json, @NonNull String key, long fallback) {
        val value = stringField(json, key);
        try { return value.isEmpty() ? fallback : Long.parseLong(value); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static double decimalField(@Nullable String json, @NonNull String key, double fallback) {
        val value = stringField(json, key);
        try { return value.isEmpty() ? fallback : Double.parseDouble(value); }
        catch (NumberFormatException ignored) { return fallback; }
    }

    private static boolean booleanField(@Nullable String json, @NonNull String key, boolean fallback) {
        val value = stringField(json, key);
        if (value.isEmpty()) return fallback;
        if ("true".equalsIgnoreCase(value)) return true;
        if ("false".equalsIgnoreCase(value)) return false;
        return fallback;
    }

    private static int playerEntityId(@NonNull String playerName) {
        val player = Bukkit.getPlayerExact(playerName);
        return player == null ? -1 : player.getEntityId();
    }

    @NonNull
    public static String jsonEscape(@Nullable String value) {
        if (value == null) return "";
        val result = new StringBuilder(value.length() + 8);
        for (int index = 0; index < value.length(); index++) {
            char character = value.charAt(index);
            switch (character) {
                case '\\' -> result.append("\\\\");
                case '"' -> result.append("\\\"");
                case '\n' -> result.append("\\n");
                case '\r' -> result.append("\\r");
                case '\t' -> result.append("\\t");
                default -> result.append(character);
            }
        }
        return result.toString();
    }

    @NonNull
    private static String unescape(@NonNull String value) {
        return value.replace("\\\\", "\\").replace("\\\"", "\"").replace("\\n", "\n").replace("\\r", "\r").replace("\\t", "\t");
    }

    private static boolean isMethod(@NonNull HttpExchange exchange, @NonNull String method) throws IOException {
        if (method.equalsIgnoreCase(exchange.getRequestMethod())) return true;
        exchange.sendResponseHeaders(405, -1);
        exchange.close();
        return false;
    }

    @NonNull
    private static String readBody(@NonNull HttpExchange exchange) throws IOException {
        try (InputStream input = exchange.getRequestBody()) {
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void respondJson(@NonNull HttpExchange exchange, int status, @NonNull String body)
        throws IOException {
        val bytes = body.getBytes(StandardCharsets.UTF_8);
        exchange.getResponseHeaders().set("Content-Type", "application/json; charset=utf-8");
        exchange.sendResponseHeaders(status, bytes.length);
        try (OutputStream output = exchange.getResponseBody()) { output.write(bytes); }
    }

    @NonNull
    private static String errorJson(@NonNull Throwable error) {
        return "{\"ok\":false,\"error\":\"" + jsonEscape(error.toString()) + "\"}";
    }
}
