package pers.neige.engine.data;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AccessLevel;
import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import org.bukkit.configuration.ConfigurationSection;
import org.bukkit.configuration.file.YamlConfiguration;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiInputData;
import pers.neige.engine.common.gui.GuiOverlayData;
import pers.neige.engine.common.gui.GuiRefreshData;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.gui.GuiTargetData;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.resource.ResourceHash;
import pers.neige.engine.gui.GuiComponent;
import pers.neige.engine.manager.GuiActionManager;
import pers.neige.neigeitems.action.Action;

/** YAML-derived server definition. Only this class knows about Bukkit YAML. */
@Getter
@AllArgsConstructor(access = AccessLevel.PRIVATE)
public final class GuiDefinition {
    @NonNull public final String id;
    @NonNull public final Object title;
    @Nullable public final Object titleFont;
    @NonNull public final Object width;
    @NonNull public final Object height;
    @NonNull public final Object backgroundColor;
    @Getter(AccessLevel.NONE) private final @NonNull Controls controls;
    @NonNull public final Map<String, String> variables;
    @NonNull public final Map<String, Object> sections;
    @NonNull public final Map<String, GuiComponent> components;
    public final boolean requiresGuiInputs;
    @NonNull public final GuiTargetData target;
    @NonNull public final GuiRefreshData refresh;
    @NonNull public final Action openAction;
    @NonNull public final Action closeAction;
    @NonNull public final Map<String, GuiPostHandler> postHandlers;
    @NonNull public final Map<String, List<Object>> clientActions;
    // Only the public, player-independent part of a definition may enter the disk cache.
    @Getter(lazy = true)
    private final @NonNull byte[] template = NbtCodec.encode(toData(Map.of(), id, null).toNbt());
    @Getter(lazy = true)
    private final @NonNull String templateHash = ResourceHash.sha256(getTemplate());

    record Controls(boolean backdrop, @NonNull String closeKey) {
        static @NonNull Controls read(@NonNull ConfigurationSection yaml) {
            return new Controls(yaml.getBoolean("backdrop", true), yaml.getString("close-key", ""));
        }
    }

    static void labelStyle(@NonNull ConfigurationSection section, @NonNull Map<String, Object> style) {
        if (section.getBoolean("fit-width", false)) {
            style.put("fit-width", true);
            if (section.isInt("max-width")) style.put("max-width", section.getInt("max-width"));
        }
        if (section.isBoolean("shadow")) style.put("shadow", section.getBoolean("shadow"));
    }

    @NonNull
    public static GuiDefinition load(@NonNull String fallbackId, @NonNull YamlConfiguration yaml,
                                     @NonNull GuiActionManager actions) {
        return load(fallbackId, yaml, actions, null);
    }

    public static @NonNull GuiDefinition load(@NonNull String fallbackId, @NonNull YamlConfiguration yaml,
                                              @NonNull GuiActionManager actions, @Nullable ConfigurationSection shared) {
        return loadSection(fallbackId, yaml, actions, shared);
    }

    public static @NonNull GuiDefinition loadSection(@NonNull String fallbackId, @NonNull ConfigurationSection yaml,
                                                     @NonNull GuiActionManager actions, @Nullable ConfigurationSection shared) {
        val id = yaml.getString("id", fallbackId);
        val variables = new LinkedHashMap<String, String>();
        val variableSection = yaml.getConfigurationSection("variables");
        if (variableSection != null) {
            for (String key : variableSection.getKeys(false)) variables.put(key, variableSection.getString(key, ""));
        }
        val sections = rawMap(yaml.getConfigurationSection("sections"));
        val components = new LinkedHashMap<String, GuiComponent>();
        val componentSection = yaml.getConfigurationSection("components");
        if (componentSection != null) loadComponents(componentSection, "", components, actions,
            new ComponentTemplates(yaml.getConfigurationSection("component-templates"), shared));
        int inputs = 0;
        boolean requiresGuiInputs = false;
        for (val component : components.values()) {
            if (!GuiInputData.isInput(component.type)) continue;
            requiresGuiInputs = ++inputs > 1 || "textarea".equals(component.type)
                || component.getStyle().containsKey("max-length");
            if (requiresGuiInputs) break;
        }
        val target = loadTarget(yaml);
        val refresh = loadRefresh(yaml);
        val clientActions = new LinkedHashMap<String, List<Object>>();
        val clientSection = yaml.getConfigurationSection("actions.client");
        if (clientSection != null) loadClientActions(clientSection, clientActions);
        ConfigurationSection postSection = yaml.getConfigurationSection("post");
        if (postSection == null) postSection = yaml.getConfigurationSection("handlers");
        val postHandlers = loadPostHandlers(postSection, actions);
        val openActions = yaml.get("actions.server.open", yaml.get("actions.open", yaml.get("open-actions")));
        val closeActions = yaml.get("actions.server.close", yaml.get("actions.close", yaml.get("close-actions")));
        return new GuiDefinition(id, value(yaml, "title", id), yaml.contains("title-font") ? value(yaml, "title-font", "") : null,
            value(yaml, "width", 320),
            value(yaml, "height", 180), value(yaml, "background-color", 0xCC202020),
            Controls.read(yaml), variables,
            sections, components, requiresGuiInputs, target, refresh, actions.compile(actionValue(openActions)),
            actions.compile(actionValue(closeActions)), postHandlers, clientActions);
    }

    @NonNull
    public GuiData toData(@Nullable Map<String, String> currentVariables, @Nullable String outputId,
                          @Nullable GuiOverlayData overlay) {
        return toData(currentVariables, outputId, overlay, Map.of());
    }

    @NonNull
    public GuiData toData(@Nullable Map<String, String> currentVariables, @Nullable String outputId,
                          @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates) {
        val values = new ArrayList<GuiComponentData>();
        for (val component : components.values()) {
            // Enter posts only the selected fields. Do not enable legacy per-keystroke uploads.
            values.add(component.toData(GuiInputData.isInput(component.type)
                && (requiresGuiInputs || component.getStyle().containsKey("submit-on-enter"))));
        }
        return new GuiData(outputId, title, width, height, backgroundColor, currentVariables, sections, values, overlay,
            slotStates, target, refresh, "", clientActions, titleFont, controls.backdrop(), controls.closeKey());
    }

    @NonNull
    private static GuiTargetData loadTarget(@NonNull ConfigurationSection yaml) {
        val raw = yaml.get("target");
        if (raw instanceof String type) return new GuiTargetData(type, "", "contains", 0);
        ConfigurationSection section = yaml.getConfigurationSection("target");
        if (section == null) return GuiTargetData.DEFAULT;
        return new GuiTargetData(section.getBoolean("enabled", true), section.getString("type", "none"),
            section.getString("match", ""), section.getString("match-mode", "contains"),
            section.getInt("priority", 0), section.getBoolean("replace", false));
    }

    @NonNull
    private static GuiRefreshData loadRefresh(@NonNull ConfigurationSection yaml) {
        val raw = yaml.get("refresh");
        if (raw instanceof String mode) return new GuiRefreshData(mode, 1, 1);
        ConfigurationSection section = yaml.getConfigurationSection("refresh");
        String mode = section == null ? yaml.getString("refresh-mode", "frame")
            : section.getString("mode", "frame");
        long tickCooldown = section == null ? yaml.getLong("refresh-tick-cooldown", 1)
            : section.getLong("tick-cooldown", 1);
        long frameCooldown = section == null ? yaml.getLong("refresh-frame-cooldown", 1)
            : section.getLong("frame-cooldown", 1);
        return new GuiRefreshData(mode, tickCooldown, frameCooldown);
    }

    @Nullable
    private static Object actionValue(@NonNull ConfigurationSection section, @NonNull String key) {
        Object value = section.get(key);
        return actionValue(value);
    }

    @NonNull
    private static List<Object> actionValue(@Nullable Object value) {
        if (value == null) return List.of();
        if (value instanceof List<?> list) return new ArrayList<>(list);
        return List.of(value);
    }

    private static void loadServerActions(@NonNull ConfigurationSection section,
                                          @NonNull Map<String, Action> target,
                                          @NonNull GuiActionManager actions) {
        for (String actionId : section.getKeys(false)) target.put(actionId, actions.compile(actionValue(section, actionId)));
    }

    private static void loadClientActions(@NonNull ConfigurationSection section,
                                          @NonNull Map<String, List<Object>> target) {
        for (String actionId : section.getKeys(false)) {
            List<Object> values = clientActionValue(section, actionId);
            if (!values.isEmpty()) target.put(actionId, values);
        }
    }

    @NonNull
    private static Map<String, GuiPostHandler> loadPostHandlers(@Nullable ConfigurationSection section,
                                                                 @NonNull GuiActionManager actions) {
        val result = new LinkedHashMap<String, GuiPostHandler>();
        if (section == null) return result;
        for (String channel : section.getKeys(false)) {
            ConfigurationSection handler = section.getConfigurationSection(channel);
            if (handler == null) continue;
            result.put(channel.toLowerCase(Locale.ROOT), new GuiPostHandler(channel,
                actions.compileGuard(handler.get("condition")),
                actions.compile(actionValue(handler.get("actions"))),
                actions.compile(actionValue(handler.get("deny")))));
        }
        return result;
    }

    @NonNull
    private static List<Object> clientActionValue(@NonNull ConfigurationSection section, @NonNull String key) {
        Object value = rawValue(section.get(key));
        if (value instanceof String || value instanceof Map<?, ?>) return List.of(value);
        if (!(value instanceof List<?> list)) return List.of();
        val result = new ArrayList<Object>();
        for (Object entry : list) if (entry != null) result.add(entry);
        return result;
    }

    /** Migration runs before the action manager exists. Expand the same templates without compiling scripts. */
    public static boolean needsInputUpgrade(@NonNull ConfigurationSection yaml, @Nullable ConfigurationSection shared) {
        val templates = new ComponentTemplates(yaml.getConfigurationSection("component-templates"), shared);
        return inputCount(yaml.getConfigurationSection("components"), templates) > 1;
    }

    // Two means the GUI needs the new capability, even for a single multiline or length-limited field.
    private static int inputCount(@Nullable ConfigurationSection children, @NonNull ComponentTemplates templates) {
        if (children == null) return 0;
        int count = 0;
        for (val key : children.getKeys(false)) {
            val instance = children.getConfigurationSection(key);
            if (instance == null) continue;
            val component = templates.enter(instance);
            val type = canonicalType(component.getString("type", "label"));
            if (GuiInputData.isInput(type)) {
                if (type.equals("textarea") || component.contains("max-length")) return 2;
                count++;
            }
            val parts = type.equals("scroll") ? "scrollable-parts" : "relative-parts";
            count += inputCount(nestedSection(component, parts), templates);
            templates.leave(instance);
            if (count > 1) return 2;
        }
        return count;
    }

    private static void loadComponents(@NonNull ConfigurationSection section, @NonNull String parentId,
                                       @NonNull Map<String, GuiComponent> target,
                                       @NonNull GuiActionManager actions, @NonNull ComponentTemplates templates) {
        for (String componentId : section.getKeys(false)) {
            val instance = section.getConfigurationSection(componentId);
            if (instance == null) continue;
            val componentSection = templates.enter(instance);
            String id = parentId.isEmpty() ? componentId : parentId + "$" + componentId;
            val componentActions = new LinkedHashMap<String, Action>();
            val clientActions = new LinkedHashMap<String, List<Object>>();
            val actionSection = componentSection.getConfigurationSection("actions");
            if (actionSection != null) {
                ConfigurationSection serverSection = actionSection.getConfigurationSection("server");
                ConfigurationSection clientSection = actionSection.getConfigurationSection("client");
                if (serverSection == null && clientSection == null) loadServerActions(actionSection, componentActions, actions);
                else {
                    if (serverSection != null) loadServerActions(serverSection, componentActions, actions);
                    if (clientSection != null) loadClientActions(clientSection, clientActions);
                }
            }
            val component = new GuiComponent(id, parentId,
                canonicalType(componentSection.getString("type", "label")),
                value(componentSection, "x", value(componentSection, "location-x", 0)),
                value(componentSection, "y", value(componentSection, "location-y", 0)),
                value(componentSection, "width", 0), value(componentSection, "height", 0),
                value(componentSection, "text", ""), value(componentSection, "color", 16777215),
                value(componentSection, "end-color", value(componentSection, "color", 16777215)),
                value(componentSection, "hover-color", 0xFF6B6B6B),
                value(componentSection, "checked-color", 0xFF4A7A4A),
                value(componentSection, "unchecked-color", 0xFF404040), value(componentSection, "path", ""),
                value(componentSection, "frames", List.of()), value(componentSection, "item", "minecraft:air"),
                value(componentSection, "count", 1), value(componentSection, "identifier", ""),
                value(componentSection, "interact", true),
                value(componentSection, "item-size", value(componentSection, "size", 16)),
                value(componentSection, "checked", false), value(componentSection, "group", ""),
                value(componentSection, "group-uncheckable", true), value(componentSection, "scroll-step", 10),
                value(componentSection, "cycle", -1), value(componentSection, "hz", 50),
                value(componentSection, "loop", true), value(componentSection, "autoplay", true),
                value(componentSection, "image-replacements", Map.of()),
                value(componentSection, "entity", "self"), value(componentSection, "entity-type", "minecraft:pig"),
                value(componentSection, "entity-player", value(componentSection, "player", "")),
                value(componentSection, "display-name", ""), value(componentSection, "entity-scale", 30),
                value(componentSection, "entity-yaw", 0), value(componentSection, "entity-pitch", 0),
                value(componentSection, "follow-mouse", true), value(componentSection, "hide-name", false),
                loadComponentRefresh(componentSection),
                componentActions, clientActions);
            if (componentSection.contains("swallow")) component.setSwallow(value(componentSection, "swallow", false));
            if (GuiInputData.isInput(component.type)) {
                component.getStyle().putAll(inputValues(component.type, componentSection));
            }
            for (val key : List.of("layout", "fill", "hover-fill", "checked-fill", "font", "font-scale", "align", "wrap", "clip")) {
                if (componentSection.contains(key)) component.getStyle().put(key, value(componentSection, key, Map.of()));
            }
            if ("item".equals(component.type)) {
                var options = itemOptions(componentSection);
                component.getStyle().putAll(options);
                // Keep previews inert on older clients too, unless actions are explicitly declared.
                if (!options.isEmpty() && !componentSection.contains("swallow")) component.setSwallow(true);
            }
            if ("label".equals(component.type)) labelStyle(componentSection, component.getStyle());
            target.put(id, component);
            val childrenKey = "scroll".equals(component.getType()) ? "scrollable-parts" : "relative-parts";
            val children = nestedSection(componentSection, childrenKey);
            if (children != null) loadComponents(children, id, target, actions, templates);
            templates.leave(instance);
        }
    }

    @NonNull
    static Map<String, Object> itemOptions(@NonNull ConfigurationSection section) {
        var options = new LinkedHashMap<String, Object>();
        for (var key : List.of("item-stack", "inventory-slot", "show-tooltip", "badge", "lines",
            "decorations", "draw", "when", "inset", "required", "mark")) {
            if (section.contains(key)) options.put(key, value(section, key, ""));
        }
        return options;
    }

    @NonNull
    static Map<String, Object> inputValues(@NonNull String type, @NonNull ConfigurationSection section) {
        return GuiInputData.readOptions(type, key -> value(section, key, null)).values(section.contains("max-length"));
    }

    @NonNull
    private static String canonicalType(@NonNull String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "0" -> "texture";
            case "1" -> "color";
            case "2" -> "gif";
            case "3" -> "button";
            case "4" -> "label";
            case "5" -> "slot";
            case "6" -> "entity";
            case "7" -> "input";
            case "8" -> "scroll";
            case "9" -> "item";
            case "10" -> "checkbox";
            case "11" -> "canvas";
            default -> value.toLowerCase(Locale.ROOT);
        };
    }

    @Nullable
    private static GuiRefreshData loadComponentRefresh(@NonNull ConfigurationSection section) {
        val raw = section.get("refresh");
        if (raw == null && !section.contains("refresh-mode")
            && !section.contains("refresh-tick-cooldown") && !section.contains("refresh-frame-cooldown")) {
            return null;
        }
        if (raw instanceof String mode) return new GuiRefreshData(mode, 1, 1);
        val refresh = section.getConfigurationSection("refresh");
        if (refresh == null) {
            return new GuiRefreshData(section.getString("refresh-mode", "frame"),
                section.getLong("refresh-tick-cooldown", 1),
                section.getLong("refresh-frame-cooldown", 1));
        }
        return new GuiRefreshData(refresh.getString("mode", "frame"),
            refresh.getLong("tick-cooldown", 1), refresh.getLong("frame-cooldown", 1));
    }

    @Nullable
    private static ConfigurationSection nestedSection(@NonNull ConfigurationSection section, @NonNull String key) {
        val result = section.getConfigurationSection(key);
        if (result != null) return result;
        String camel = "scrollable-parts".equals(key) ? "scrollableParts" : "relativeParts";
        return section.getConfigurationSection(camel);
    }

    @Nullable
    private static Object value(@NonNull ConfigurationSection section, @NonNull String key, @Nullable Object fallback) {
        val nested = section.getConfigurationSection(key);
        if (nested != null) return rawValue(nested);
        val value = section.get(key);
        return value == null ? fallback : rawValue(value);
    }

    @NonNull
    private static Map<String, Object> rawMap(@Nullable ConfigurationSection section) {
        val value = rawValue(section);
        if (!(value instanceof Map<?, ?> map)) return new LinkedHashMap<>();
        val result = new LinkedHashMap<String, Object>();
        for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), entry.getValue());
        return result;
    }

    @Nullable
    private static Object rawValue(@Nullable Object value) {
        if (value instanceof ConfigurationSection section) {
            val result = new LinkedHashMap<String, Object>();
            for (String key : section.getKeys(false)) result.put(key, rawValue(section.get(key)));
            return result;
        }
        if (value instanceof Map<?, ?> map) {
            val result = new LinkedHashMap<String, Object>();
            for (Map.Entry<?, ?> entry : map.entrySet()) result.put(String.valueOf(entry.getKey()), rawValue(entry.getValue()));
            return result;
        }
        if (value instanceof Iterable<?> iterable) {
            val result = new ArrayList<Object>();
            for (Object entry : iterable) result.add(rawValue(entry));
            return result;
        }
        return value;
    }
}
