package pers.neige.engine.manager;

import pers.neige.engine.platform.ServerAccess;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import com.germmc.mysqlsafermodified.utils.FoliaScheduler;
import pers.neige.engine.NeigeEnginePlugin;
import pers.neige.engine.common.gui.GuiInputData;
import pers.neige.engine.common.gui.GuiOverlayData;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.NbtTag;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.config.ConfigFolder;
import pers.neige.engine.data.GuiDefinition;
import pers.neige.engine.data.ItemCondition;
import pers.neige.engine.data.ItemMatcher;
import pers.neige.engine.data.TooltipRule;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.storage.EngineSlot;
import pers.neige.engine.storage.SlotUserManager;
import pers.neige.engine.user.GuiOverlaySession;
import pers.neige.engine.user.GuiInstance;
import pers.neige.engine.user.GuiComponentInstance;
import pers.neige.engine.user.GuiSession;
import org.bukkit.Bukkit;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.entity.Player;
import org.bukkit.Material;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.ApiStatus;
import org.jetbrains.annotations.Nullable;
import pers.neige.neigeitems.action.Action;

@RequiredArgsConstructor
@Getter(AccessLevel.PACKAGE)
public final class GuiManager {
    private final @NonNull NeigeEnginePlugin plugin;
    private final @NonNull GuiActionManager actions;
    private final @NonNull Map<String, GuiDefinition> definitions = new LinkedHashMap<>();
    private volatile @NonNull HealthBarCatalog healthBars = HealthBarCatalog.EMPTY;
    private final @NonNull Map<Player, Set<String>> cachedTemplates = new java.util.concurrent.ConcurrentHashMap<>();
    private final @NonNull Map<String, TooltipRule> tooltipMappings = new LinkedHashMap<>();
    private final @NonNull ItemConditionManager itemConditions = new ItemConditionManager();
    private final @NonNull Map<UUID, GuiSession> sessions = new java.util.concurrent.ConcurrentHashMap<>();
    private final @NonNull Map<UUID, PlayerOverlays> overlays = new java.util.concurrent.ConcurrentHashMap<>();
    @Getter(AccessLevel.NONE)
    private final @NonNull GuiSessionWrites sessionWrites = new GuiSessionWrites();

    private static final class PlayerOverlays extends java.util.concurrent.ConcurrentHashMap<String, GuiOverlaySession> {
        int projections;
        @Nullable UUID watchedWorld;
    }

    /**
     * Returns the active screen for this definition ID, otherwise the overlay with this instance ID.
     * If both have the same ID the screen wins. In an action or post, use the original
     * {@code gui-instance} context parameter to identify the exact source before starting work.
     */
    @Nullable
    public GuiInstance findInstance(@Nullable Player player, @Nullable String guiId) {
        if (player == null || guiId == null || guiId.isBlank()) return null;
        return findInstance(player, guiId, "");
    }

    @Nullable
    GuiInstance findInstance(@NonNull Player player, @NonNull String guiId, @NonNull String sessionId) {
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player && session.isActive()
            && session.definition.id.equals(guiId) && session.matchesSession(sessionId)) return session;
        val overlay = overlay(player, guiId);
        return overlay != null && overlay.player == player && overlay.isActive()
            && overlay.matchesSession(sessionId) ? overlay : null;
    }

    public void reload() {
        val apply = prepareReload();
        if (apply != null) apply.run();
    }

    public record Prepared(@NonNull Map<String, ItemCondition> named, @NonNull EntityConditionCatalog namedEntities,
                           @NonNull Runnable apply) implements Runnable {
        public Prepared(@NonNull Map<String, ItemCondition> named, @NonNull Runnable apply) {
            this(named, EntityConditionCatalog.EMPTY, apply);
        }
        @Override public void run() { apply.run(); }
    }

    public @Nullable Runnable prepareReload() {
        return prepareDefinitions();
    }

    /** Accept flat selectors for callers that do not use nested components. */
    public @NonNull NbtCompound getHealthBars() {
        return healthBars.legacy();
    }

    public void writeHealthBars(@NonNull NbtCompound reply, @NonNull ClientLink link) {
        healthBars.writeTo(reply, link);
    }

    public @NonNull EntityConditionCatalog entityConditions() {
        return healthBars.entities();
    }

    public @Nullable Prepared prepareDefinitions() {
        val root = plugin.getDataFolder().toPath();
        val loaded = new LinkedHashMap<String, GuiDefinition>();
        try {
            val shared = ConfigFolder.TEMPLATES.load(root);
            for (val name : shared.getKeys(false)) {
                val template = shared.getConfigurationSection(name);
                if (template == null || !template.isConfigurationSection("root") || template.contains("root.template")) {
                    throw new IOException("component-templates/ 中 " + name + " 的 root 不正确");
                }
            }
            val conditions = itemConditions.prepareReload(ConfigFolder.CONDITIONS.load(root));
            val legacy = new HashSet<String>();
            val mappings = loadTooltips(ConfigFolder.tooltips(root, legacy, conditions.named().keySet(), plugin.getLogger()),
                legacy, conditions.named());
            val files = root.resolve("gui").toFile().listFiles((dir, name) -> name.endsWith(".yml") || name.endsWith(".yaml"));
            if (files == null) throw new IOException("无法读取 gui/ 目录");
            for (val file : files) {
                try {
                    val yaml = ConfigFolder.gui(file.toPath());
                    val definition = GuiDefinition.load(stripExtension(file.getName()), yaml, actions, shared);
                    if (loaded.putIfAbsent(definition.id, definition) != null) throw new IOException("重复界面标识 " + definition.id);
                } catch (RuntimeException error) {
                    throw new IOException("请检查 gui/" + file.getName() + " 及引用的组件模板");
                }
            }
            val bars = HealthBarCatalog.load(ConfigFolder.HEALTH_BARS.load(root),
                ConfigFolder.ENTITY_CONDITIONS.load(root), (id, section) -> {
                    val inline = section.getConfigurationSection("gui");
                    val gui = inline == null ? loaded.get(section.getString("gui", ""))
                        : GuiDefinition.loadSection("health-" + id, inline, actions, shared);
                    if (gui == null || gui.components.isEmpty() || gui.components.size() > 64) return null;
                    return gui.toData(gui.variables, gui.id, null).toNbt();
                });
            return new Prepared(conditions.named(), bars.entities(), () -> {
                healthBars = bars;
                apply(loaded, mappings, conditions);
            });
        } catch (IOException | RuntimeException error) {
            plugin.getLogger().warning("组件模板、物品条件、实体条件、物品提示或界面加载失败，保留原配置。"
                + (error instanceof IOException ? error.getMessage() : error.getClass().getSimpleName()));
            return null;
        }
    }

    private synchronized void apply(@NonNull Map<String, GuiDefinition> loaded, @NonNull Map<String, TooltipRule> mappings,
                                    @NonNull Runnable conditions) {
        definitions.clear();
        definitions.putAll(loaded);
        cachedTemplates.clear();
        tooltipMappings.clear();
        tooltipMappings.putAll(mappings);
        conditions.run();
        plugin.recordEvent("gui-reload:" + definitions.size());
        plugin.recordEvent("tooltip-reload:" + tooltipMappings.size());
        pushTooltipData();
        pushInterfaceData();
    }

    static @NonNull Map<String, TooltipRule> loadTooltips(@NonNull ConfigurationSection mappings, @NonNull Set<String> legacy,
                                                          @NonNull Map<String, ItemCondition> named) throws IOException {
        val result = new LinkedHashMap<String, TooltipRule>();
        for (val itemId : mappings.getKeys(false)) {
            val raw = mappings.get(itemId);
            if (raw instanceof String guiId && !guiId.isBlank()) {
                result.put(itemId, new TooltipRule(itemId, guiId.trim(), "", Map.of(), ""));
                continue;
            }
            val mapping = mappings.getConfigurationSection(itemId);
            val guiId = mapping == null ? "" : mapping.getString("gui", mapping.getString("id", ""));
            if (guiId.isBlank()) throw new IOException("tooltips/ 中 " + itemId + " 缺少 gui");
            if (!legacy.contains(itemId)) {
                val matcher = ItemMatcher.load(mapping, "tooltips/ 中 " + itemId, named);
                result.put(itemId, new TooltipRule(false, itemId, guiId.trim(), "", matcher.inline(), matcher.expression()));
                continue;
            }
            val inlineCondition = ItemMatcher.legacyInline(mapping, "tooltips/ 中 " + itemId, named);
            val conditionId = mapping.get("item-condition") instanceof String id ? id : "";
            val rule = mapping.getString("rule", "");
            result.put(itemId, new TooltipRule(itemId, guiId.trim(), conditionId, inlineCondition, rule));
        }
        return result;
    }

    public void sendTooltipData(@NonNull Player player) {
        Map<String, TooltipRule> mappings;
        Map<String, GuiDefinition> loaded;
        Map<String, Map<String, Object>> named;
        synchronized (this) {
            mappings = new LinkedHashMap<>(tooltipMappings);
            loaded = new LinkedHashMap<>(definitions);
            named = itemConditions.rawConditions();
        }
        val result = new NbtCompound();
        val values = new NbtCompound();
        val conditions = new NbtCompound();
        // Tooltips may be sent before the capability handshake. Old clients only consume the original keys.
        val componentMappings = new NbtCompound();
        val materialMappings = new NbtCompound();
        val rules = new NbtCompound();
        val componentConditions = new NbtCompound();
        for (val entry : named.entrySet()) {
            val destination = ItemConditionManager.usesComponents(entry.getValue()) ? componentConditions : conditions;
            destination.putCompound(entry.getKey(), NbtCompound.fromMap(entry.getValue()));
        }
        for (val entry : mappings.entrySet()) {
            val rule = entry.getValue();
            val definition = loaded.get(rule.getGuiId());
            if (definition == null) continue;
            val tooltip = definition.toData(definition.variables,
                "tooltip:" + entry.getKey(), null).toNbt();
            if (!rule.getInlineCondition().isEmpty()) {
                tooltip.putCompound("item-condition", NbtCompound.fromMap(rule.getInlineCondition()));
            }
            if (!rule.getConditionId().isBlank()) tooltip.putString("condition-id", rule.getConditionId());
            if (!rule.getRule().isBlank()) tooltip.putString("rule", rule.getRule());
            if (!rule.isLegacy()) {
                rules.putCompound(entry.getKey(), tooltip);
                continue;
            }
            if (ItemConditionManager.requiresCanonicalMaterial(named, rule.getInlineCondition(),
                rule.getConditionId(), rule.getRule())) {
                materialMappings.putCompound(entry.getKey(), tooltip);
                continue;
            }
            val destination = ItemConditionManager.requiresComponents(named, rule.getInlineCondition(),
                rule.getConditionId(), rule.getRule()) ? componentMappings : values;
            destination.putCompound(entry.getKey(), tooltip);
        }
        result.putCompound("mappings", values);
        if (!rules.values().isEmpty()) result.putCompound("item-rules", rules);
        if (!conditions.values().isEmpty()) result.putCompound("conditions", conditions);
        if (!componentMappings.values().isEmpty()) result.putCompound("component-mappings", componentMappings);
        if (!materialMappings.values().isEmpty()) result.putCompound("material-mappings", materialMappings);
        if (!componentConditions.values().isEmpty()) result.putCompound("component-conditions", componentConditions);
        plugin.sendPayload(player, "tooltip-data", "tooltips", result);
    }

    private void pushTooltipData() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            FoliaScheduler.runEntity(plugin, player,
                () -> sendTooltipData(player), () -> { });
        }
    }

    public void sendInterfaceData(@NonNull Player player) {
        Map<String, GuiDefinition> loaded;
        synchronized (this) {
            loaded = new LinkedHashMap<>(definitions);
        }
        val result = new NbtCompound();
        val hashes = new NbtList();
        val values = new NbtCompound();
        for (val entry : loaded.entrySet()) {
            val definition = entry.getValue();
            hashes.add(definition.getTemplateHash());
            if (!definition.target.active()) continue;
            values.putCompound(entry.getKey(), definition.toData(definition.variables,
                "interface:" + entry.getKey(), null).toNbt());
        }
        result.putCompound("mappings", values);
        result.putList("definition-hashes", hashes);
        plugin.sendPayload(player, "interface-data", "interfaces", result);
    }

    public synchronized void confirmTemplates(@NonNull Player player, @NonNull NbtCompound data) {
        val hashes = data.getCompound("hashes");
        if (hashes == null || !player.isOnline()) return;
        val known = cachedTemplates.computeIfAbsent(player, ignored -> java.util.concurrent.ConcurrentHashMap.newKeySet());
        for (val definition : definitions.values()) {
            val hash = definition.getTemplateHash();
            if (hashes.contains(hash) && known.add(hash)) {
                plugin.recordEvent("gui-cached:" + player.getName() + ":" + definition.id);
            }
        }
    }

    private @NonNull NbtCompound openTag(@NonNull GuiInstance session, @NonNull String id,
                                          @Nullable GuiOverlayData overlay) {
        val definition = session.definition;
        val hash = definition.getTemplateHash();
        val known = cachedTemplates.getOrDefault(session.player, Set.of()).contains(hash);
        val data = new NbtCompound().putString("id", id).putString("session", session.sessionId)
            .putString("definition-hash", hash);
        if (!known) data.putByteArray("definition", definition.getTemplate());
        if (overlay != null) data.putCompound("overlay", overlay.toNbt());
        if (!session.variables.isEmpty()) data.putCompound("variables", variablesTag(session.variables));
        putSlots(data, session.player, definition);
        plugin.recordEvent("gui-definition:" + id + (known ? ":cached" : ":full"));
        return data;
    }

    private void pushInterfaceData() {
        for (Player player : Bukkit.getOnlinePlayers()) {
            FoliaScheduler.runEntity(plugin, player, () -> sendInterfaceData(player), () -> { });
        }
    }

    /** A missed open can also have lost subsequent updates. Recover from the same live session. */
    public @Nullable NbtCompound retryOpen(@NonNull Player player, @NonNull String id, @NonNull NbtCompound original) {
        val instance = findInstance(player, id, original.getString("session", ""));
        if (instance == null) return null;
        instance.variableBatch.invalidate();
        val result = new NbtCompound();
        original.values().forEach(result::putTag);
        result.putCompound("variables", variablesTag(instance.variables));
        result.remove("slots");
        putSlots(result, player, instance.definition);
        return result;
    }

    @NonNull
    public String interfaceStateJson() {
        synchronized (this) {
            long count = definitions.values().stream().filter(definition -> definition.target.active()).count();
            return "{\"mappings\":" + count + "}";
        }
    }

    @NonNull
    public String tooltipStateJson() {
        synchronized (this) {
            return "{\"mappings\":" + tooltipMappings.size() + "}";
        }
    }

    @NonNull
    public ItemConditionManager itemConditions() {
        return itemConditions;
    }

    @NonNull
    public static Map<String, Object> rawMap(@NonNull ConfigurationSection section) {
        val result = new LinkedHashMap<String, Object>();
        for (String key : section.getKeys(false)) result.put(key, rawValue(section.get(key)));
        return result;
    }

    @Nullable
    private static Object rawValue(@Nullable Object value) {
        if (value instanceof ConfigurationSection section) return rawMap(section);
        if (value instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), rawValue(entry.getValue()));
            return result;
        }
        if (value instanceof Iterable<?> iterable) {
            val result = new ArrayList<Object>();
            for (Object item : iterable) result.add(rawValue(item));
            return result;
        }
        return value;
    }

    @NonNull
    public List<String> ids() {
        synchronized (this) {
            return new ArrayList<>(definitions.keySet());
        }
    }

    public @Nullable String currentScreen(@NonNull Player player) {
        val session = sessions.get(player.getUniqueId());
        return session == null || session.player != player ? null : session.definition.id;
    }

    public @NonNull Set<String> overlayIds(@NonNull Player player) {
        val visible = overlays.get(player.getUniqueId());
        if (visible == null) return Set.of();
        val ids = new HashSet<String>();
        visible.forEach((id, view) -> { if (view.player == player) ids.add(id); });
        return Set.copyOf(ids);
    }

    public void open(@NonNull Player player, @NonNull String id) {
        final @Nullable GuiDefinition definition;
        synchronized (this) {
            definition = definitions.get(id);
        }
        if (definition == null) throw new IllegalArgumentException("Unknown GUI: " + id);
        if (definition.requiresGuiInputs) {
            val effects = plugin.getEffects();
            val link = effects == null ? null : effects.link(player);
            if (link == null || !link.ready() || !link.supports(ClientCapabilities.GUI_INPUTS)) {
                plugin.recordEvent("gui-open-unsupported:" + player.getName() + ":" + id + ":gui-inputs");
                player.sendMessage("此界面需要多输入框支持，请确认 NeigeEngine 客户端已更新并完成连接。");
                return;
            }
        }
        val old = sessions.remove(player.getUniqueId());
        if (old != null) {
            old.close();
            plugin.recordEvent("gui-replace:" + player.getName() + ":" + old.definition.id);
        }
        val session = new GuiSession(player, definition);
        sessions.put(player.getUniqueId(), session);
        plugin.recordEvent("gui-open:" + player.getName() + ":" + id);
        plugin.sendPayload(player, "open", id, openTag(session, id, null));
        runAction(session, definition.openAction, id, "open", "");
    }

    public void close(@NonNull Player player, @NonNull String reason) {
        var session = sessions.get(player.getUniqueId());
        if (session == null) return;
        plugin.recordEvent("gui-close:" + player.getName() + ":" + session.definition.id + ":" + reason);
        runAction(session, session.definition.closeAction, session.definition.id, "close", reason);
        session.close();
        sessions.remove(player.getUniqueId(), session);
        plugin.sendPayload(player, "close", session.definition.id,
            new NbtCompound().putString("session", session.sessionId));
    }

    public void handleClientAction(@NonNull Player player, @NonNull String guiId, @NonNull NbtCompound data) {
        val clientSession = data.getString("session", "");
        val instance = clientSession.isBlank() ? null : findInstance(player, guiId, clientSession);
        if (instance == null) {
            plugin.recordEvent("client-action-ignored:session:" + guiId);
            return;
        }
        val definition = instance.definition;
        val action = data.getString("action", "");
        val componentId = data.getString("component", "");
        val value = data.getString("value", "");
        plugin.recordEvent("client-action-handled:" + guiId + ":" + componentId + ":" + action);
        if ("close".equals(action)) {
            if (instance instanceof GuiSession) close(player, "client");
            else closeOverlay(player, guiId, "client");
            return;
        }
        val component = definition.components.get(componentId);
        if (component == null) return;
        if ("change".equals(action) && GuiInputData.isInput(component.type)) {
            val input = GuiInputData.read(component.type, component.getStyle().get("max-length"));
            if (value.length() > input.maxLength() || !value.equals(input.normalize(value))) return;
        }
        instance.variableBatch.flush();
        if (GuiSlots.mapped(component) && ("click".equals(action) || "right".equals(action)
            || "drag".equals(action) || "number-key".equals(action))) {
            val accepted = new GuiSlots(plugin, instance, guiId, player).interact(componentId, action, data);
            if (findInstance(player, guiId, clientSession) != instance) return;
            sendState(instance, guiId);
            if (!accepted) return;
        }
        instance.markComponentRefreshed(componentId);
        val componentState = instance.component(componentId);
        if (componentState != null) componentState.setValue(value);
        val compiled = component.actions.get(action);
        if (compiled != null) {
            plugin.recordEvent("gui-action:" + player.getName() + ":" + guiId + ":" + componentId + ":" + action);
            runAction(instance, compiled, guiId, action, value);
        }
    }

    public void openOverlay(@NonNull Player player, @NonNull String definitionId, @NonNull String type,
                     @Nullable String overlayId, int entityId,
                     double worldX, double worldY, double worldZ, double offsetX, double offsetY,
                     double offsetZ, long durationTicks) {
        openOverlay(player, definitionId, type, overlayId, entityId, worldX, worldY, worldZ,
            offsetX, offsetY, offsetZ, durationTicks, false, 1.0D, 5.0D, true);
    }

    public void openOverlay(@NonNull Player player, @NonNull String definitionId, @NonNull String type,
                     @Nullable String overlayId, int entityId,
                     double worldX, double worldY, double worldZ, double offsetX, double offsetY,
                     double offsetZ, long durationTicks, boolean distanceScale,
                     double scaleReferenceDistance, double scaleMinDistance, boolean throughWorld) {
        openOverlay(player, definitionId, type, overlayId, entityId, worldX, worldY, worldZ,
            offsetX, offsetY, offsetZ, durationTicks, distanceScale, scaleReferenceDistance,
            scaleMinDistance, throughWorld, entityId >= 0 ? "entity" : "location", "absolute",
            "face-player", 0.0D, 0.0D);
    }

    /** Opens a projected GUI with explicit binding, offset, and orientation semantics. */
    public void openOverlay(@NonNull Player player, @NonNull String definitionId, @NonNull String type,
                     @Nullable String overlayId, int entityId,
                     double worldX, double worldY, double worldZ, double offsetX, double offsetY,
                     double offsetZ, long durationTicks, boolean distanceScale,
                     double scaleReferenceDistance, double scaleMinDistance, boolean throughWorld,
                     @NonNull String binding, @NonNull String offsetMode, @NonNull String orientation,
                     double fixedYaw, double fixedPitch) {
        final @Nullable GuiDefinition definition;
        synchronized (this) { definition = definitions.get(definitionId); }
        if (definition == null) throw new IllegalArgumentException("Unknown GUI: " + definitionId);
        if (!"hud".equals(type) && !"world".equals(type)) {
            throw new IllegalArgumentException("Overlay type must be hud or world");
        }
        val normalizedBinding = "entity".equalsIgnoreCase(binding) ? "entity" : "location";
        val boundEntityId = "entity".equals(normalizedBinding) ? entityId : -1;
        val normalizedOffsetMode = "relative".equalsIgnoreCase(offsetMode) ? "relative" : "absolute";
        val normalizedOrientation = "fixed".equalsIgnoreCase(orientation) ? "fixed" : "face-player";
        val key = overlayId == null || overlayId.isEmpty() ? definitionId : overlayId;
        val playerOverlays = overlays.computeIfAbsent(player.getUniqueId(), ignored -> new PlayerOverlays());
        val old = playerOverlays.remove(key);
        if (old != null) {
            if (old.worldId != null) playerOverlays.projections--;
            old.close();
            plugin.sendPayload(player, "overlay-close", key,
                new NbtCompound().putString("session", old.sessionId));
        }
        val session = new GuiOverlaySession(key, type, player, definition, boundEntityId,
            worldX, worldY, worldZ, offsetX, offsetY, offsetZ, durationTicks, distanceScale,
            scaleReferenceDistance, scaleMinDistance, throughWorld, normalizedBinding,
            normalizedOffsetMode, normalizedOrientation, finite(fixedYaw), finite(fixedPitch));
        playerOverlays.put(key, session);
        if (session.worldId != null) {
            playerOverlays.projections++;
            if (playerOverlays.watchedWorld == null) watchWorld(player, playerOverlays);
        }
        val overlay = new GuiOverlayData(type, 0, 0, boundEntityId, worldX, worldY, worldZ,
            offsetX, offsetY, offsetZ, durationTicks, distanceScale, scaleReferenceDistance,
            scaleMinDistance, throughWorld, normalizedBinding, normalizedOffsetMode,
            normalizedOrientation, finite(fixedYaw), finite(fixedPitch));
        plugin.sendPayload(player, "hud".equals(type) ? "hud-open" : "world-open", key, openTag(session, key, overlay));
        plugin.recordEvent("gui-overlay-open:" + player.getName() + ":" + type + ":" + key);
        runAction(session, definition.openAction, key, "open", "");
        if (durationTicks > 0) {
            player.getScheduler().execute(plugin, () -> {
                if (overlay(player, key) == session) closeOverlay(player, key, "expired");
            }, null, durationTicks);
        }
    }

    public void setOverlayVariable(@NonNull Player player, @NonNull String overlayId,
                                   @NonNull String key, @NonNull String value) {
        val session = overlay(player, overlayId);
        if (session != null && session.player == player) setVariable(session, overlayId, key, value);
    }

    private void watchWorld(@NonNull Player player, @NonNull PlayerOverlays values) {
        // Folia async teleports can bypass PlayerChangedWorldEvent. Check once per viewer, not per projection.
        values.watchedWorld = player.getWorld().getUID();
        player.getScheduler().runAtFixedRate(plugin, task -> {
            if (values.projections == 0 || overlays.get(player.getUniqueId()) != values) {
                values.watchedWorld = null;
                task.cancel();
                return;
            }
            val world = player.getWorld().getUID();
            if (world.equals(values.watchedWorld)) return;
            values.watchedWorld = world;
            values.forEach((key, session) -> {
                if (session.worldId != null && !world.equals(session.worldId) && values.get(key) == session) {
                    closeOverlay(player, key, "world-change");
                }
            });
        }, null, 1L, 1L);
    }

    public void closeOverlay(@NonNull Player player, @NonNull String overlayId, @NonNull String reason) {
        val playerOverlays = overlays.get(player.getUniqueId());
        var session = playerOverlays == null ? null : playerOverlays.get(overlayId);
        val data = new NbtCompound();
        if (session != null) data.putString("session", session.sessionId);
        plugin.sendPayload(player, "overlay-close", overlayId, data);
        if (playerOverlays == null) return;
        session = playerOverlays.get(overlayId);
        if (session == null) return;
        plugin.recordEvent("gui-overlay-close:" + player.getName() + ":" + overlayId + ":" + reason);
        runAction(session, session.definition.closeAction, overlayId, "close", reason);
        session.close();
        if (playerOverlays.remove(overlayId, session) && session.worldId != null) playerOverlays.projections--;
        if (playerOverlays.isEmpty()) overlays.remove(player.getUniqueId(), playerOverlays);
    }

    @Nullable
    private GuiOverlaySession overlay(@NonNull Player player, @NonNull String overlayId) {
        val values = overlays.get(player.getUniqueId());
        return values == null ? null : values.get(overlayId);
    }

    public boolean isCurrentSession(@NonNull Player player, @NonNull String sessionId) {
        val session = sessions.get(player.getUniqueId());
        return session != null && session.sessionId.equals(sessionId);
    }

    public boolean isCurrentOverlaySession(@NonNull Player player, @NonNull String overlayId,
                                           @NonNull String sessionId) {
        val session = overlay(player, overlayId);
        return session != null && session.sessionId.equals(sessionId);
    }

    public void setVariable(@NonNull Player player, @NonNull String key, @NonNull String value) {
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player) setVariable(session, session.definition.id, key, value);
    }

    /**
     * Writes only to the original session. Capture the IDs from the action or post's
     * {@code gui-instance} before starting delayed work, even when the same ID can be reopened.
     * On the player's owning thread the result is immediate. Otherwise the entity scheduler
     * rechecks the source on that thread before writing. Never block a tick thread on the result.
     *
     * @param player the original player object
     * @param guiId screen definition ID or {@link GuiOverlaySession#overlayId} for a HUD or world GUI
     * @param sessionId exact {@link GuiInstance#sessionId} of the source
     * @param key variable name
     * @param value new server-side value
     * @return true once written to the server instance, without waiting for delivery or rendering.
     *         Missing or blank IDs, a stale source, disconnect, rejected or retired task, or
     *         shutdown before execution yield false. Completion callbacks may run on any thread.
     */
    public @NonNull CompletableFuture<Boolean> setSessionVariable(@NonNull Player player, @Nullable String guiId,
            @Nullable String sessionId, @NonNull String key, @NonNull String value) {
        if (guiId == null || guiId.isBlank() || sessionId == null || sessionId.isBlank() || !plugin.isEnabled()) {
            return CompletableFuture.completedFuture(false);
        }
        return sessionWrites.submit(() -> findInstance(player, guiId, sessionId), Bukkit.isOwnedByCurrentRegion(player),
            (run, retired) -> player.getScheduler().execute(plugin, run, retired, 1L), instance -> {
                // CraftPlayer.isOnline() alone also accepts a new connection with the same UUID.
                if (!plugin.isEnabled() || Bukkit.getPlayer(instance.playerId) != player || !ServerAccess.connected(player)) return false;
                if (instance instanceof GuiOverlaySession overlay && overlay.worldId != null
                    && !overlay.worldId.equals(player.getWorld().getUID())) return false;
                return writeVariable(instance, guiId, key, value);
            });
    }

    /** Internal plugin shutdown hook. The entity scheduler skips both callbacks after disable. */
    @ApiStatus.Internal
    public void stopSessionWrites() {
        sessionWrites.close();
    }

    private void setVariable(@NonNull GuiInstance instance, @NonNull String guiId, @NonNull String key,
                             @NonNull String value) {
        val player = instance.player;
        // Bind before crossing threads. A delayed write must not target a newly opened GUI.
        if (Bukkit.isOwnedByCurrentRegion(player)) writeVariable(instance, guiId, key, value);
        else player.getScheduler().execute(plugin, () -> writeVariable(instance, guiId, key, value), null, 1L);
    }

    private boolean writeVariable(@NonNull GuiInstance instance, @NonNull String guiId, @NonNull String key,
                                  @NonNull String value) {
        if (!instance.isActive()) return false;
        val player = instance.player;
        instance.variableBatch.set(Bukkit.getCurrentTick(), key, value, task -> {
            if (!player.getScheduler().execute(plugin, task, null, 1L)) instance.variableBatch.discard();
        }, () -> sendState(instance, guiId));
        val prefix = instance instanceof GuiSession ? "gui-variable:" + player.getName()
            : "gui-overlay-variable:" + player.getName() + ":" + guiId;
        plugin.recordEvent(prefix + ":" + key + "=" + value);
        return true;
    }

    /** Refresh only open views bound to this persistent slot. */
    public void refreshSlot(@NonNull Player player, @NonNull String container, int slot) {
        val session = sessions.get(player.getUniqueId());
        if (session != null && session.player == player && GuiSlots.references(session.definition, container, slot)) {
            sendState(session, session.definition.id);
        }
        val visible = overlays.get(player.getUniqueId());
        if (visible == null) return;
        for (val overlay : visible.values()) {
            if (overlay.player == player && GuiSlots.references(overlay.definition, container, slot)) {
                sendState(overlay, overlay.overlayId);
            }
        }
    }

    private void sendState(@NonNull GuiInstance instance, @NonNull String guiId) {
        val player = instance.player;
        val type = instance instanceof GuiSession ? "update" : "overlay-update";
        if (!player.isOnline() || findInstance(player, guiId, instance.sessionId) != instance
            || !plugin.trySendPayload(player, type, guiId,
                stateTag(player, instance.definition, instance.variables).putString("session", instance.sessionId))) {
            instance.variableBatch.invalidate();
        }
    }

    @NonNull
    public String stateJson(@NonNull String playerName) {
        val player = Bukkit.getPlayerExact(playerName);
        val session = player == null ? null : sessions.get(player.getUniqueId());
        val json = new StringBuilder("{\"active\":");
        if (session == null) {
            json.append("false");
        } else {
            json.append("true,\"player\":\"").append(NeigeEnginePlugin.jsonEscape(playerName))
                .append("\",\"gui\":\"").append(NeigeEnginePlugin.jsonEscape(session.definition.id))
                .append("\",\"session\":\"").append(NeigeEnginePlugin.jsonEscape(session.sessionId))
                .append("\",\"type\":\"").append(NeigeEnginePlugin.jsonEscape(session.type))
                .append("\",\"created-at\":").append(session.createdAt)
                .append(",\"variables\":").append(variablesJson(session.variables))
                .append(",\"components\":").append(componentStateJson(session));
        }
        return json.append(",\"loaded\":[").append(joinQuoted(ids())).append("]}").toString();
    }

    public void closeOnQuit(@NonNull Player player) {
        cachedTemplates.remove(player);
        val id = player.getUniqueId();
        val session = sessions.get(id);
        if (session != null && session.player == player && sessions.remove(id, session)) session.close();
        val playerOverlays = overlays.get(id);
        if (playerOverlays == null) return;
        playerOverlays.forEach((key, value) -> {
            if (value.player == player && playerOverlays.remove(key, value)) value.close();
        });
        if (playerOverlays.isEmpty()) overlays.remove(id, playerOverlays);
    }

    @NonNull
    public String overlaysStateJson(@NonNull String playerName) {
        val player = Bukkit.getPlayerExact(playerName);
        val values = player == null ? null : overlays.get(player.getUniqueId());
        val result = new StringBuilder("{");
        if (values != null) {
            int index = 0;
            for (val overlay : values.values()) {
                if (index++ > 0) result.append(',');
                result.append('"').append(NeigeEnginePlugin.jsonEscape(overlay.overlayId)).append("\":{\"type\":\"")
                    .append(NeigeEnginePlugin.jsonEscape(overlay.type)).append("\",\"gui\":\"")
                    .append(NeigeEnginePlugin.jsonEscape(overlay.definition.id)).append("\",\"distance-scale\":")
                    .append(overlay.distanceScale).append(",\"distance-scale-reference-distance\":")
                    .append(overlay.scaleReferenceDistance).append(",\"distance-scale-min-distance\":")
                    .append(overlay.scaleMinDistance).append(",\"through-world\":")
                    .append(overlay.throughWorld).append(",\"binding\":\"")
                    .append(NeigeEnginePlugin.jsonEscape(overlay.binding)).append("\",\"offset-mode\":\"")
                    .append(NeigeEnginePlugin.jsonEscape(overlay.offsetMode)).append("\",\"orientation\":\"")
                    .append(NeigeEnginePlugin.jsonEscape(overlay.orientation)).append("\",\"fixed-yaw\":")
                    .append(overlay.fixedYaw).append(",\"fixed-pitch\":").append(overlay.fixedPitch)
                    .append(",\"entity-id\":").append(overlay.entityId)
                    .append(",\"world-x\":").append(overlay.worldX)
                    .append(",\"world-y\":").append(overlay.worldY)
                    .append(",\"world-z\":").append(overlay.worldZ)
                    .append(",\"offset-x\":").append(overlay.offsetX)
                    .append(",\"offset-y\":").append(overlay.offsetY)
                    .append(",\"offset-z\":").append(overlay.offsetZ).append('}');
            }
        }
        return result.append('}').toString();
    }

    public void setSlot(@NonNull Player player, @Nullable String containerId, int slot,
                        @Nullable String itemId, int amount) {
        if (containerId == null || containerId.isEmpty()) throw new IllegalArgumentException("container is required");
        if (slot < 0) throw new IllegalArgumentException("slot must not be negative");
        val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
        if (user == null) throw new IllegalStateException("Player slot data is not loaded");
        final ItemStack item;
        if (itemId == null || itemId.isEmpty() || amount <= 0) {
            item = null;
        } else {
            var materialName = itemId;
            val separator = materialName.indexOf(':');
            if (separator >= 0) materialName = materialName.substring(separator + 1);
            val material = Material.matchMaterial(materialName);
            if (material == null || material.isAir()) throw new IllegalArgumentException("Unknown item: " + itemId);
            item = new ItemStack(material);
        }
        val container = user.getSlotContainer(containerId);
        container.lock();
        try {
            if (!container.setSlot(plugin, slot, item, amount)) {
                throw new IllegalStateException("Slot change was cancelled");
            }
        } finally {
            container.unlock();
        }
        plugin.recordEvent("slot-set:" + player.getName() + ":" + containerId + ":" + slot);
    }

    /** Test-fixture helper for preparing a real vanilla slot before opening a GUI. */
    public void setPlayerSlot(@NonNull Player player, @Nullable String slot,
                              @Nullable String itemId, int amount) {
        ItemStack item = null;
        if (itemId != null && !itemId.isEmpty() && amount > 0) {
            var materialName = itemId;
            val separator = materialName.indexOf(':');
            if (separator >= 0) materialName = materialName.substring(separator + 1);
            val material = Material.matchMaterial(materialName);
            if (material == null || material.isAir()) throw new IllegalArgumentException("Unknown item: " + itemId);
            item = new ItemStack(material, amount);
        }
        val value = slot == null ? "" : slot.toLowerCase(Locale.ROOT);
        val inventory = player.getInventory();
        switch (value) {
            case "main-hand", "main_hand", "mainhand" -> inventory.setItemInMainHand(item);
            case "off-hand", "off_hand", "offhand" -> inventory.setItemInOffHand(item);
            default -> throw new IllegalArgumentException("Unsupported player slot: " + slot);
        }
        player.updateInventory();
        player.setItemOnCursor(new ItemStack(Material.AIR));
        plugin.recordEvent("player-slot-set:" + player.getName() + ":" + value);
    }

    @NonNull
    public String slotStateJson(@NonNull Player player, @NonNull String containerId) {
        val user = SlotUserManager.INSTANCE.get(player.getUniqueId());
        if (user == null) throw new IllegalStateException("Player slot data is not loaded");
        val container = user.getSlotContainer(containerId);
        container.lock();
        try {
            val occupied = container.getOccupiedSlots(Integer.MAX_VALUE);
            val result = new StringBuilder("{\"container\":\"")
                .append(NeigeEnginePlugin.jsonEscape(containerId)).append("\",\"total-amount\":")
                .append(container.getTotalAmount()).append(",\"slots\":[");
            int index = 0;
            for (Map.Entry<Integer, EngineSlot> entry : occupied.entrySet()) {
                if (index++ > 0) result.append(',');
                result.append(slotJson(entry.getKey(), entry.getValue()));
            }
            return result.append("]}").toString();
        } finally {
            container.unlock();
        }
    }

    @NonNull
    private static String componentStateJson(@NonNull GuiInstance instance) {
        val result = new StringBuilder("{");
        int index = 0;
        for (GuiComponentInstance component : instance.components.values()) {
            if (index++ > 0) result.append(',');
            result.append('"').append(NeigeEnginePlugin.jsonEscape(component.getId())).append("\":{\"type\":\"")
                .append(NeigeEnginePlugin.jsonEscape(component.getType())).append("\",\"visible\":")
                .append(component.isVisible()).append(",\"refresh-count\":").append(component.getRefreshCount());
            if (component.getValue() != null) result.append(",\"value\":\"")
                .append(NeigeEnginePlugin.jsonEscape(String.valueOf(component.getValue()))).append('"');
            result.append('}');
        }
        return result.append('}').toString();
    }

    @NonNull
    private static String slotJson(int slotIndex, @NonNull EngineSlot slot) {
        return "{\"slot\":" + slotIndex + ",\"item\":\""
            + NeigeEnginePlugin.jsonEscape(slot.getItemStack().getType().getKey().toString())
            + "\",\"amount\":" + slot.getAmount() + "}";
    }

    @NonNull
    private NbtCompound stateTag(@NonNull Player player, @NonNull GuiDefinition definition,
                                 @NonNull Map<String, String> variables) {
        val result = variablesTag(variables);
        putSlots(result, player, definition);
        return result;
    }

    private void putSlots(@NonNull NbtCompound result, @NonNull Player player, @NonNull GuiDefinition definition) {
        val states = GuiSlots.slotStates(player, definition);
        if (!states.isEmpty()) {
            val slots = new NbtCompound();
            for (val entry : states.entrySet()) {
                slots.putCompound(entry.getKey(), entry.getValue().toNbt());
            }
            result.putCompound("slots", slots);
        }
    }

    private static double finite(double value) {
        return Double.isFinite(value) ? value : 0.0D;
    }

    private void runAction(@NonNull GuiInstance instance, @NonNull Action action, @NonNull String guiId,
                           @NonNull String actionId, @NonNull String value) {
        val params = new LinkedHashMap<String, Object>();
        params.put("gui", guiId);
        params.put("action", actionId);
        params.put("value", value);
        params.put("guiManager", actions);
        val context = instance.actionContext(actions, params);
        action.eval(context).whenComplete((result, error) -> {
            if (error != null) {
                plugin.getLogger().log(java.util.logging.Level.WARNING, "GUI action failed: " + guiId + ":" + actionId, error);
            }
        });
    }

    @NonNull
    private static String variablesJson(@NonNull Map<String, String> variables) {
        val json = new StringBuilder("{");
        int index = 0;
        for (Map.Entry<String, String> entry : variables.entrySet()) {
            if (index++ > 0) json.append(',');
            json.append('"').append(NeigeEnginePlugin.jsonEscape(entry.getKey())).append("\":\"")
                .append(NeigeEnginePlugin.jsonEscape(entry.getValue())).append('"');
        }
        return json.append('}').toString();
    }

    @NonNull
    private static NbtCompound variablesTag(@NonNull Map<String, String> variables) {
        val result = new NbtCompound();
        for (Map.Entry<String, String> entry : variables.entrySet()) result.putString(entry.getKey(), entry.getValue());
        return result;
    }

    @NonNull
    private static String joinQuoted(@NonNull List<String> values) {
        val result = new StringBuilder();
        for (int index = 0; index < values.size(); index++) {
            if (index > 0) result.append(',');
            result.append('"').append(NeigeEnginePlugin.jsonEscape(values.get(index))).append('"');
        }
        return result.toString();
    }

    @NonNull
    private static String stripExtension(@NonNull String name) {
        int index = name.lastIndexOf('.');
        return index < 0 ? name : name.substring(0, index);
    }
}
