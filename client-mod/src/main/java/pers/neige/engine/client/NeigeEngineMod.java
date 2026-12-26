package pers.neige.engine.client;

import java.util.LinkedHashMap;
import java.util.ArrayDeque;
import java.util.Deque;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;
import java.util.function.Consumer;
import net.minecraft.client.Minecraft;
import net.minecraft.network.protocol.common.ServerboundCustomPayloadPacket;
import net.neoforged.fml.common.Mod;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterClientCommandsEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.level.LevelEvent;
import lombok.Getter;
import lombok.NonNull;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.effect.ClientEffects;
import pers.neige.engine.client.effect.camera.CameraPath;
import pers.neige.engine.client.effect.screen.ClientEnvironment;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.client.map.MapHud;
import pers.neige.engine.client.gui.GuiScreen;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.gui.PendingPosts;
import pers.neige.engine.client.gui.overlay.OverlayManager;
import pers.neige.engine.client.gui.overlay.HealthBars;
import pers.neige.engine.client.gui.tooltip.TooltipManager;
import pers.neige.engine.client.gui.interfaceview.InterfaceManager;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.client.network.GuiPayload;
import pers.neige.engine.client.resource.ClientResourceManager;
import pers.neige.engine.client.resource.GuiTemplateCache;

@Mod(NeigeEngineMod.MOD_ID)
public final class NeigeEngineMod {
    public static final @NonNull String MOD_ID = "neigeengine";
    @Getter
    private static final @NonNull ActionManager ACTIONS = new ActionManager();
    private static final @NonNull ClientEffects EFFECTS = new ClientEffects();
    @Getter
    private static final @NonNull OverlayManager OVERLAYS = new OverlayManager();
    @Getter
    private static final @NonNull TooltipManager TOOLTIPS = new TooltipManager();
    @Getter
    private static final @NonNull InterfaceManager INTERFACES = new InterfaceManager();
    @Getter
    private static final @NonNull ClientResourceManager RESOURCES = new ClientResourceManager();
    private static @Nullable GuiTemplateCache templates;
    private static final @NonNull Deque<PendingAction> ACTION_QUEUE = new ArrayDeque<>();
    /** Session tombstones prevent delayed GUI-open retries from reopening a closed screen. */
    private static final @NonNull Map<String, String> CLOSED_GUI_SESSIONS = new ConcurrentHashMap<>();
    private static final @NonNull Map<String, Integer> PAYLOAD_COUNTS = new ConcurrentHashMap<>();
    private static final @NonNull PendingPosts PENDING_POSTS = new PendingPosts(NeigeEngineMod::isPostActive);
    private static final @NonNull AtomicLong POST_SEQUENCE = new AtomicLong();
    private static final @NonNull Deque<String> PAYLOAD_HISTORY = new ArrayDeque<>();
    private static final @NonNull Deque<String> ACTION_HISTORY = new ArrayDeque<>();
    private static volatile @NonNull String lastPayload = "";
    private static volatile long connectionGeneration;
    private static volatile @NonNull String lastConnectionEvent = "startup";
    private static volatile long lastConnectionChange = System.currentTimeMillis();
    private static volatile boolean payloadHandlerRegistered;
    private static volatile @NonNull String lastReceivedPayload = "";
    private static volatile @NonNull String lastReceivedThread = "";
    private static volatile long lastReceivedAt;

    public NeigeEngineMod() {
        ClientBootstrap.register(RESOURCES, OVERLAYS, INTERFACES, NeigeEngineMod::onClientTick);
        NeoForge.EVENT_BUS.register(TOOLTIPS);
        NeoForge.EVENT_BUS.register(INTERFACES);
        NeoForge.EVENT_BUS.addListener(RESOURCES::onPackScreenClosed);
        NeoForge.EVENT_BUS.addListener(NeigeEngineMod::onLoggingIn);
        NeoForge.EVENT_BUS.addListener(NeigeEngineMod::onLoggingOut);
        NeoForge.EVENT_BUS.addListener(NeigeEngineMod::onLevelUnload);
        NeoForge.EVENT_BUS.addListener(NeigeEngineMod::registerClientCommands);
        EFFECTS.register(ACTIONS);
    }

    public static ActionManager actions() {
        return ACTIONS;
    }

    public static @NonNull String effectStateJson() {
        return EFFECTS.stateJson();
    }

    public static @NonNull String voiceStateJson() { return EFFECTS.voiceStateJson(); }

    public static boolean voiceTest(@NonNull String operation) { return EFFECTS.voiceTest(operation); }

    public static boolean itemModel(@NonNull net.minecraft.client.renderer.item.ItemStackRenderState state,
                                    @NonNull net.minecraft.world.item.ItemStack stack,
                                    @NonNull net.minecraft.world.item.ItemDisplayContext display) {
        return EFFECTS.itemModel(state, stack, display);
    }

    public static boolean activateBoundButton(@NonNull String id) {
        return EFFECTS.button(id);
    }

    public static @NonNull MapHud mapHud() {
        return EFFECTS.mapHud();
    }

    public static @NonNull HealthBars healthBars() { return OVERLAYS.getHealthBars(); }

    public static @Nullable CameraPath.Pose cameraPose(@NonNull net.minecraft.client.Camera camera, float delta) {
        return EFFECTS.cameraPose(camera, delta);
    }

    public static @NonNull ClientEnvironment environment() {
        return EFFECTS.getEnvironment();
    }

    /**
     * Registers a client-side world effect factory. Call once during client mod initialization.
     * This permanent registration survives resource reloads and server changes without release notifications.
     * A rejected registration leaves the original factory in place.
     *
     * @param type exact, case-sensitive {@code type} in the server's {@code effect-extensions/} preset
     * @param factory creates the reusable asset when a preset is resolved
     * @throws IllegalArgumentException if the type is blank, built in (including {@code environment})
     *                                  or already registered
     */
    public static void registerEffectType(@NonNull String type, @NonNull EffectAsset.Factory factory) {
        EFFECTS.registerType(type, factory);
    }

    /**
     * Registers a removable world effect type. Registration and removal are thread-safe.
     * The handle immediately removes only this registration. Playback cleanup and release are deferred
     * to the client. Neither this method nor its handle waits for in-flight loads or draws to complete.
     * A type can be registered again immediately after removal.
     *
     * <p>Stopping playback allows reuse of the cached asset. Reload, session reset, removal and normal
     * client shutdown can retire assets. The engine invokes the callback once per retired asset identity
     * on the client thread after its last CPU use. This gives no GPU completion guarantee.
     * Keep the callback short. It may register or remove a type. A failing callback is not retried.
     *
     * @param type exact, case-sensitive type name in the public preset
     * @param factory creates assets owned exclusively by this registration
     * @param onRelease releases the extension's resources for the supplied asset
     * @return idempotent unregister handle for this registration
     * @throws IllegalArgumentException if the type is blank, built in or already registered
     */
    public static @NonNull Runnable registerEffectType(@NonNull String type, @NonNull EffectAsset.Factory factory,
                                                       @NonNull Consumer<? super EffectAsset> onRelease) {
        return EFFECTS.registerType(type, factory, onRelease);
    }

    public static @NonNull String overlayStateJson() {
        return OVERLAYS.stateJson();
    }

    public static @NonNull String tooltipStateJson() {
        return TOOLTIPS.stateJson();
    }

    public static @NonNull String interfaceStateJson() {
        return INTERFACES.stateJson();
    }

    public static boolean replacesChat(@NonNull net.minecraft.client.gui.screens.ChatScreen screen) {
        return INTERFACES.replacesChat(screen);
    }

    public static @NonNull String resourceStateJson() {
        return RESOURCES.stateJson();
    }

    public static @NonNull ClientResourceManager resources() {
        return RESOURCES;
    }

    /** Test-bridge and key-binding entry point for the same local refresh command. */
    public static void refreshResources() {
        RESOURCES.refresh();
    }

    public static @NonNull String payloadStateJson() {
        val counts = new LinkedHashMap<String, Integer>(PAYLOAD_COUNTS);
        val result = new StringBuilder("{\"last\":\"")
            .append(escape(lastPayload)).append("\",\"connection-generation\":")
            .append(connectionGeneration)
            .append(",\"last-connection-event\":\"")
            .append(escape(lastConnectionEvent))
            .append("\",\"last-connection-change\":")
            .append(lastConnectionChange)
            .append(",\"channel\":\"neigeengine:main\"")
            .append(",\"encoding\":\"GuiPayload(kind=UTF-8,gui-id=UTF-8,data=byte-array;data=NbtCodec-v1)\"")
            .append(",\"handler-registered\":")
            .append(payloadHandlerRegistered)
            .append(",\"handler-thread\":\"network-handler\"")
            .append(",\"last-received\":\"").append(escape(lastReceivedPayload))
            .append("\",\"last-received-thread\":\"").append(escape(lastReceivedThread))
            .append("\",\"last-received-at\":").append(lastReceivedAt)
            .append(",\"pending-posts\":").append(PENDING_POSTS.size())
            .append(",\"counts\":{");
        int index = 0;
        for (Map.Entry<String, Integer> entry : counts.entrySet()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(escape(entry.getKey())).append("\":").append(entry.getValue());
        }
        result.append("},\"history\":[");
        synchronized (PAYLOAD_HISTORY) {
            int historyIndex = 0;
            for (String entry : PAYLOAD_HISTORY) {
                if (historyIndex++ > 0) result.append(',');
                result.append('"').append(escape(entry)).append('"');
            }
        }
        result.append("],\"actions\":[");
        synchronized (ACTION_HISTORY) {
            int actionIndex = 0;
            for (String entry : ACTION_HISTORY) {
                if (actionIndex++ > 0) result.append(',');
                result.append('\"').append(escape(entry)).append('\"');
            }
        }
        return result.append("],\"screen-lifecycle\":")
            .append(GuiScreen.lifecycleStateJson()).append(",\"resources\":")
            .append(RESOURCES.stateJson()).append('}').toString();
    }

    public static void recordClientAction(@NonNull String guiId, @NonNull String component, @NonNull String action,
                                          @Nullable String sessionId, boolean sent) {
        val value = guiId + ":" + component + ":" + action + ":"
            + (sessionId == null || sessionId.isBlank() ? "" : Integer.toHexString(sessionId.hashCode()))
            + ":sent=" + sent;
        synchronized (ACTION_HISTORY) {
            while (ACTION_HISTORY.size() >= 32) ACTION_HISTORY.removeFirst();
            ACTION_HISTORY.addLast(value);
        }
    }

    /** Sends a client-originated GUI action through the vanilla custom-payload packet path. */
    public static boolean queueClientAction(@NonNull GuiActionPayload payload, @NonNull String guiId,
                                             @NonNull String component, @NonNull String action,
                                             @NonNull String sessionId) {
        val minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.connection == null) {
            recordClientAction(guiId, component, action, sessionId, false);
            return false;
        }
        synchronized (ACTION_QUEUE) {
            ACTION_QUEUE.addLast(new PendingAction(payload, guiId, component, action, sessionId));
        }
        return true;
    }

    public static boolean queueResourceAction(@NonNull GuiActionPayload payload) {
        val minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.connection == null) {
            recordPayloadHistory("resource-action-not-connected:" + payload.kind());
            return false;
        }
        synchronized (ACTION_QUEUE) {
            ACTION_QUEUE.addLast(new PendingAction(payload, "resources", "", payload.kind(), ""));
        }
        return true;
    }

    /** Sends one client Map to a named server handler and completes with its response Map. */
    public static @NonNull CompletableFuture<Map<String, Object>> post(@Nullable String channel,
                                                                        @Nullable Map<String, Object> input) {
        return post(Minecraft.getInstance().gui.screen() instanceof GuiScreen gui ? gui : null, channel, input);
    }

    /** Posts through the active GUI; scripts implicitly carry that GUI id. */
    public static @NonNull CompletableFuture<Map<String, Object>> post(@Nullable ClientGuiSession screen,
                                                                       @Nullable String channel,
                                                                       @Nullable Map<String, Object> input) {
        if (screen == null || screen.sessionId().isBlank()) {
            return CompletableFuture.failedFuture(new IllegalStateException("No active server GUI"));
        }
        val requestId = Long.toUnsignedString(POST_SEQUENCE.incrementAndGet(), 36)
            + "-" + Long.toUnsignedString(connectionGeneration, 36)
            + "-" + UUID.randomUUID().toString().replace("-", "").substring(0, 8);
        val result = PENDING_POSTS.start(requestId, screen);
        if (result.isDone()) return result;
        try {
            val data = new NbtCompound()
                .putString("request-id", requestId)
                .putString("channel", channel == null ? "" : channel)
                .putString("gui-id", screen.guiId())
                .putString("session", screen.sessionId())
                .putCompound("input", NbtCompound.fromMap(input == null ? Map.of() : input));
            if (!queueClientAction(new GuiActionPayload("post", "post", NbtCodec.encode(data)),
                "post", channel == null ? "" : channel, "post", requestId)) {
                result.cancel(false);
            }
        } catch (Throwable error) {
            result.completeExceptionally(error);
        }
        return result;
    }

    public static boolean isPostActive(@NonNull ClientGuiSession owner) {
        if (owner instanceof GuiScreen screen) return !screen.isDisposed() && Minecraft.getInstance().gui.screen() == screen;
        return !(owner instanceof pers.neige.engine.client.gui.overlay.OverlayInstance overlay) || OVERLAYS.isCurrent(overlay);
    }

    public static void cancelPosts(@NonNull ClientGuiSession owner) {
        PENDING_POSTS.cancel(owner);
    }

    private static void onClientTick(ClientTickEvent.@NonNull Post event) {
        OVERLAYS.tick(event);
        TOOLTIPS.tick(event);
        INTERFACES.tick(event);
        EFFECTS.tick();
        @Nullable PendingAction action;
        synchronized (ACTION_QUEUE) {
            do {
                action = ACTION_QUEUE.pollFirst();
            } while (action != null && "post".equals(action.payload().kind()) && !PENDING_POSTS.contains(action.sessionId()));
        }
        if (action == null) return;
        val minecraft = Minecraft.getInstance();
        if (minecraft.player == null || minecraft.player.connection == null) {
            recordClientAction(action.guiId(), action.component(), action.action(), action.sessionId(), false);
            if ("post".equals(action.payload().kind())) {
                val pending = PENDING_POSTS.take(action.sessionId());
                if (pending != null) pending.cancel(false);
            }
            return;
        }
        minecraft.player.connection.send(new ServerboundCustomPayloadPacket(action.payload()));
        recordClientAction(action.guiId(), action.component(), action.action(), action.sessionId(), true);
    }

    static void registered() {
        payloadHandlerRegistered = true;
    }

    static void receive(@NonNull GuiPayload payload, @NonNull Consumer<Runnable> enqueue) {
        if ("voice".equals(payload.kind())) {
            enqueue.accept(() -> EFFECTS.voicePacket(payload.guiId(), payload.data()));
            return;
        }
        lastReceivedPayload = payload.kind() + ":" + payload.guiId();
        lastReceivedThread = Thread.currentThread().getName();
        lastReceivedAt = System.currentTimeMillis();
        recordPayloadHistory("received:" + payload.kind() + ":" + payload.guiId());
        queuePayloadAcknowledgement(payload);
        enqueue.accept(() -> handle(payload));
    }

    private static @NonNull GuiTemplateCache templates() {
        if (templates == null) templates = new GuiTemplateCache(Minecraft.getInstance().gameDirectory.toPath()
            .resolve("neige-engine").resolve("gui-cache"));
        return templates;
    }

    private static void confirmTemplates(@NonNull NbtCompound hashes) {
        if (hashes.values().isEmpty()) return;
        queueResourceAction(new GuiActionPayload("gui-cached", "interfaces",
            NbtCodec.encode(new NbtCompound().putCompound("hashes", hashes))));
    }

    private static @NonNull GuiData openData(@NonNull NbtCompound data) throws java.io.IOException {
        val gui = templates().open(data);
        if (data.contains("definition")) {
            confirmTemplates(new NbtCompound().putBoolean(data.getString("definition-hash", ""), true));
            recordPayloadHistory("definition-full:" + gui.id());
        } else if (data.contains("definition-hash")) {
            recordPayloadHistory("definition-cached:" + gui.id());
        }
        return gui;
    }

    private static void handle(@NonNull GuiPayload payload) {
        val minecraft = Minecraft.getInstance();
        lastPayload = payload.kind() + ":" + payload.guiId();
        PAYLOAD_COUNTS.merge(payload.kind(), 1, Integer::sum);
        final NbtCompound data;
        try {
            data = payload.tag();
        } catch (java.io.IOException error) {
            synchronized (PAYLOAD_HISTORY) {
                while (PAYLOAD_HISTORY.size() >= 32) PAYLOAD_HISTORY.removeFirst();
                PAYLOAD_HISTORY.addLast(payload.kind() + ":" + payload.guiId() + ":decode-error");
            }
            return;
        }
        val session = data.getString("session", "");
        val historyEntry = payload.kind() + ":" + payload.guiId() + ":"
            + (session.isBlank() ? "" : Integer.toHexString(session.hashCode()))
            + ("update".equals(payload.kind()) ? ":u=" + data.getLong("update-sequence", -1L) : "");
        synchronized (PAYLOAD_HISTORY) {
            while (PAYLOAD_HISTORY.size() >= 32) PAYLOAD_HISTORY.removeFirst();
            PAYLOAD_HISTORY.addLast(historyEntry);
        }
        try {
            switch (payload.kind()) {
                case "client-link", "client-status", "effect-data", "play-effect", "stop-effect", "animate-model",
                     "entity-model", "weapon-action", "costume", "block-model", "block-animation", "block-model-snapshot",
                     "block-speed-snapshot", "block-dig",
                     "camera", "navigate", "map-data", "map-align",
                     "map-image", "map-align-result", "client-event", "voice-groups" ->
                    EFFECTS.receive(payload.kind(), payload.guiId(), data);
                case "open" -> {
                    if (!session.isBlank() && session.equals(CLOSED_GUI_SESSIONS.get(payload.guiId()))) {
                        recordPayloadHistory("open-ignored-closed:" + payload.guiId());
                        return;
                    }
                    if (!session.isBlank()) CLOSED_GUI_SESSIONS.remove(payload.guiId());
                    if (minecraft.gui.screen() instanceof GuiScreen screen
                        && screen.guiId().equals(payload.guiId()) && screen.sessionMatches(session)) {
                        recordPayloadHistory("open-ignored-duplicate:" + payload.guiId());
                    } else {
                        minecraft.setScreenAndShow(new GuiScreen(openData(data)));
                    }
                }
                case "update" -> {
                    if (minecraft.gui.screen() instanceof GuiScreen screen
                        && screen.guiId().equals(payload.guiId()) && screen.sessionMatches(session)) {
                        screen.updateVariables(data);
                    }
                }
                case "close" -> {
                    val closeSession = data.getString("session", "");
                    if (!closeSession.isBlank()) CLOSED_GUI_SESSIONS.put(payload.guiId(), closeSession);
                    if (minecraft.gui.screen() instanceof GuiScreen screen
                        && screen.guiId().equals(payload.guiId()) && screen.sessionMatches(closeSession)) {
                        minecraft.setScreenAndShow(null);
                    }
                }
                case "hud-open" -> {
                    recordPayloadHistory("dispatch:hud-open:" + payload.guiId()
                        + ":before=" + OVERLAYS.contains(payload.guiId()));
                    OVERLAYS.open("hud", openData(data));
                    recordPayloadHistory("dispatch:hud-open:" + payload.guiId()
                        + ":after=" + OVERLAYS.contains(payload.guiId()));
                }
                case "world-open" -> {
                    recordPayloadHistory("dispatch:world-open:" + payload.guiId()
                        + ":before=" + OVERLAYS.contains(payload.guiId()));
                    OVERLAYS.open("world", openData(data));
                    recordPayloadHistory("dispatch:world-open:" + payload.guiId()
                        + ":after=" + OVERLAYS.contains(payload.guiId()));
                }
                case "overlay-update" -> OVERLAYS.update(payload.guiId(), data);
                case "overlay-close" -> OVERLAYS.close(payload.guiId(), data.getString("session", ""));
                case "tooltip-data" -> TOOLTIPS.update(data);
                case "interface-data" -> {
                    INTERFACES.update(data);
                    confirmTemplates(templates().available(data.getList("definition-hashes")));
                }
                case "resource-manifest" -> RESOURCES.receiveManifest(data);
                case "resource-data" -> RESOURCES.receiveData(data);
                case "resource-limit" -> {
                    RESOURCES.receiveLimit(data);
                    recordPayloadHistory("resource-limit:" + data.getString("path", ""));
                }
                case "post-response" -> handlePostResponse(data);
                default -> { }
            }
        } catch (Throwable error) {
            recordPayloadHistory("handle-error:" + payload.kind() + ":" + error.getClass().getSimpleName());
        }
    }

    private static void handlePostResponse(@NonNull NbtCompound data) {
        val requestId = data.getString("request-id", "");
        val future = PENDING_POSTS.take(requestId);
        if (future == null) return;
        val error = data.getString("error", "");
        if (!error.isBlank()) {
            future.completeExceptionally(new IllegalStateException("Server post failed: " + error));
            return;
        }
        val output = data.getCompound("output");
        future.complete(output == null ? Map.of() : output.toJava());
    }

    private static void queuePayloadAcknowledgement(@NonNull GuiPayload payload) {
        if (!"open".equals(payload.kind()) && !"hud-open".equals(payload.kind())
            && !"world-open".equals(payload.kind()) && !"close".equals(payload.kind())
            && !"overlay-close".equals(payload.kind())) return;
        try {
            val data = payload.tag();
            val acknowledgement = new GuiActionPayload(
                "ack", payload.guiId(), NbtCodec.encode(new NbtCompound()
                    .putString("payload-kind", payload.kind())
                    .putString("session", data.getString("session", "")))
            );
            val minecraft = Minecraft.getInstance();
            val session = data.getString("session", "");
            if (minecraft.player != null && minecraft.player.connection != null) {
                minecraft.player.connection.send(new ServerboundCustomPayloadPacket(acknowledgement));
                recordClientAction(payload.guiId(), "", "ack", session, true);
            } else {
                synchronized (ACTION_QUEUE) {
                    ACTION_QUEUE.addLast(new PendingAction(acknowledgement, payload.guiId(), "", "ack", session));
                }
            }
        } catch (java.io.IOException error) {
            recordPayloadHistory("ack-decode-error:" + payload.kind() + ":" + payload.guiId());
        }
    }

    public static void recordPostCallback() {
        recordPayloadHistory("post-callback");
    }

    private static void recordPayloadHistory(@NonNull String value) {
        synchronized (PAYLOAD_HISTORY) {
            while (PAYLOAD_HISTORY.size() >= 32) PAYLOAD_HISTORY.removeFirst();
            PAYLOAD_HISTORY.addLast(value);
        }
    }

    private static void onLevelUnload(@NonNull LevelEvent.Unload event) {
        // setLevel posts this before replacing the current ClientLevel, including on a dimension change.
        if (!(event.getLevel() instanceof net.minecraft.client.multiplayer.ClientLevel level)
            || level != Minecraft.getInstance().level) return;
        OVERLAYS.closeWorld();
        EFFECTS.unloadWorld();
    }

    private static void onLoggingOut(@NonNull ClientPlayerNetworkEvent.LoggingOut event) {
        ClientBootstrap.disconnect();
        markConnectionEvent("logging-out");
        EFFECTS.clear();
        synchronized (ACTION_QUEUE) {
            ACTION_QUEUE.clear();
            CLOSED_GUI_SESSIONS.clear();
        }
        PENDING_POSTS.cancel(null);
        templates = null;
        OVERLAYS.clear();
        TOOLTIPS.update(new NbtCompound());
        INTERFACES.update(new NbtCompound());
        RESOURCES.disconnect();
    }

    private static void onLoggingIn(@NonNull ClientPlayerNetworkEvent.LoggingIn event) {
        markConnectionEvent("logging-in");
    }

    private static void registerClientCommands(@NonNull RegisterClientCommandsEvent event) {
        RESOURCES.registerCommand(event.getDispatcher());
        EFFECTS.registerCommands(event.getDispatcher());
    }

    private static void markConnectionEvent(@NonNull String event) {
        connectionGeneration++;
        lastConnectionEvent = event;
        lastConnectionChange = System.currentTimeMillis();
        recordPayloadHistory("connection:" + event);
    }

    private record PendingAction(@NonNull GuiActionPayload payload, @NonNull String guiId,
                                 @NonNull String component, @NonNull String action, @NonNull String sessionId) { }

    private static @NonNull String escape(@NonNull String value) {
        return value.replace("\\", "\\\\").replace("\"", "\\\"");
    }
}
