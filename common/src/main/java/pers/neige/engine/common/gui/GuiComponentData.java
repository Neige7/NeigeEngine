package pers.neige.engine.common.gui;

import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.nbt.NbtList;
import pers.neige.engine.common.nbt.NbtTag;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Shared component definition. Only non-default values are written to the wire. */
@Getter
public final class GuiComponentData {
    private static final @NonNull Map<String, Object> DEFAULTS = createDefaults();
    @NonNull
    private final String id;
    @NonNull
    private final String parent;
    @NonNull
    private final String type;
    @NonNull
    private final Map<String, Object> values;
    @NonNull
    private final List<String> serverActions;
    private final boolean serverActionsDeclared;
    @NonNull
    private final Map<String, List<Object>> clientActions;
    @Nullable
    private final GuiRefreshData refresh;

    public GuiComponentData(@Nullable String id, @Nullable String parent, @Nullable String type,
                            @Nullable Map<String, Object> values,
                            @Nullable Map<String, List<Object>> clientActions) {
        this(id, parent, type, values, null, clientActions);
    }

    public GuiComponentData(@Nullable String id, @Nullable String parent, @Nullable String type,
                            @Nullable Map<String, Object> values, @Nullable List<String> serverActions,
                            @Nullable Map<String, List<Object>> clientActions) {
        this(id, parent, type, values, serverActions, clientActions, null);
    }

    public GuiComponentData(@Nullable String id, @Nullable String parent, @Nullable String type,
                            @Nullable Map<String, Object> values, @Nullable List<String> serverActions,
                            @Nullable Map<String, List<Object>> clientActions,
                            @Nullable GuiRefreshData refresh) {
        this.id = id == null ? "" : id;
        this.parent = parent == null ? "" : parent;
        this.type = type == null || type.isEmpty() ? "label" : type;
        this.values = copyValues(values);
        this.serverActionsDeclared = serverActions != null;
        this.serverActions = serverActions == null ? List.of() : List.copyOf(serverActions);
        this.clientActions = copyActions(clientActions);
        this.refresh = refresh;
    }

    @NonNull
    public static GuiComponentData fromNbt(@NonNull NbtCompound tag) {
        val valueTag = tag.getCompound("values");
        val values = valueTag == null ? new LinkedHashMap<String, Object>() : valueTag.toJava();
        val serverActionTag = tag.getList("server-actions");
        val serverActions = serverActionTag == null ? null : new ArrayList<String>();
        if (serverActionTag != null) {
            for (NbtTag value : serverActionTag.values()) serverActions.add(value.asString(""));
        }
        val refreshTag = tag.getCompound("refresh");
        return new GuiComponentData(tag.getString("id", ""), tag.getString("parent", ""),
            tag.getString("type", "label"), values, serverActions, readActions(tag),
            refreshTag == null ? null : GuiRefreshData.fromNbt(refreshTag));
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound().putString("id", id);
        if (!parent.isEmpty()) tag.putString("parent", parent);
        if (!"label".equals(type)) tag.putString("type", type);
        if (serverActionsDeclared) tag.putList("server-actions", NbtList.fromIterable(serverActions));
        val valueTag = new NbtCompound();
        for (Map.Entry<String, Object> entry : values.entrySet()) {
            if (!isDefault(entry.getKey(), entry.getValue())) valueTag.put(entry.getKey(), entry.getValue());
        }
        if (!valueTag.values().isEmpty()) tag.putCompound("values", valueTag);
        if (!clientActions.isEmpty()) {
            val actionTag = new NbtCompound();
            for (Map.Entry<String, List<Object>> entry : clientActions.entrySet()) {
                actionTag.putList(entry.getKey(), NbtList.fromIterable(entry.getValue()));
            }
            tag.putCompound("client-actions", actionTag);
        }
        // An explicit frame policy overrides a slower parent even when its tag is empty.
        if (refresh != null) tag.putCompound("refresh", refresh.toNbt());
        return tag;
    }

    @NonNull
    public String id() { return id; }

    @NonNull
    public String parent() { return parent; }

    @NonNull
    public String type() { return type; }

    /** Returns only explicitly configured values; omitted values use {@link #value(String)}. */
    @NonNull
    public Map<String, Object> values() { return values; }

    @NonNull
    public List<String> serverActions() { return serverActions; }

    public boolean serverActionsDeclared() { return serverActionsDeclared; }

    @NonNull
    public Map<String, List<Object>> clientActions() { return clientActions; }

    @Nullable
    public GuiRefreshData refresh() { return refresh; }

    @Nullable
    public Object value(@NonNull String key) {
        if (values.containsKey(key)) return values.get(key);
        if ("end-color".equals(key)) return values.getOrDefault("color", DEFAULTS.get("color"));
        return DEFAULTS.get(key);
    }

    @NonNull
    public static Map<String, Object> defaults() {
        return DEFAULTS;
    }

    private static Map<String, Object> createDefaults() {
        val result = new LinkedHashMap<String, Object>();
        result.put("x", 0);
        result.put("y", 0);
        result.put("width", 0);
        result.put("height", 0);
        result.put("text", "");
        result.put("fit-width", false);
        result.put("color", 0xFFFFFF);
        result.put("hover-color", 0xFF6B6B6B);
        result.put("checked-color", 0xFF4A7A4A);
        result.put("unchecked-color", 0xFF404040);
        result.put("path", "");
        result.put("frames", List.of());
        result.put("item", "minecraft:air");
        result.put("count", 1);
        result.put("identifier", "");
        result.put("interact", true);
        result.put("item-size", 16);
        result.put("checked", false);
        result.put("group", "");
        result.put("group-uncheckable", true);
        result.put("scroll-step", 10);
        result.put("cycle", -1);
        result.put("hz", 50);
        result.put("loop", true);
        result.put("autoplay", true);
        result.put("image-replacements", Map.of());
        result.put("entity", "self");
        result.put("entity-type", "minecraft:pig");
        result.put("entity-player", "");
        result.put("display-name", "");
        result.put("entity-scale", 30);
        result.put("entity-yaw", 0);
        result.put("entity-pitch", 0);
        result.put("follow-mouse", true);
        result.put("hide-name", false);
        return Collections.unmodifiableMap(result);
    }

    private boolean isDefault(@NonNull String key, @Nullable Object value) {
        val expected = "end-color".equals(key)
            ? values.getOrDefault("color", DEFAULTS.get("color")) : DEFAULTS.get(key);
        return expected != null && NbtTag.equivalent(value, expected);
    }

    @NonNull
    private static Map<String, Object> copyValues(@Nullable Map<String, Object> source) {
        val result = new LinkedHashMap<String, Object>();
        if (source != null) result.putAll(source);
        return Collections.unmodifiableMap(result);
    }

    @NonNull
    static Map<String, List<Object>> readActions(@NonNull NbtCompound tag) {
        val actionTag = tag.getCompound("client-actions");
        if (actionTag == null) return Map.of();
        val actions = new LinkedHashMap<String, List<Object>>();
        for (val entry : actionTag.values().entrySet()) {
            if (entry.getValue().type() != NbtTag.Type.LIST) continue;
            actions.put(entry.getKey(), new ArrayList<>(((NbtList) entry.getValue().value()).toJava()));
        }
        return actions;
    }

    @NonNull
    static Map<String, List<Object>> copyActions(@Nullable Map<String, List<Object>> source) {
        val result = new LinkedHashMap<String, List<Object>>();
        if (source != null) {
            for (Map.Entry<String, List<Object>> entry : source.entrySet()) {
                if (entry.getValue() == null || entry.getValue().isEmpty()) continue;
                result.put(entry.getKey(), List.copyOf(entry.getValue()));
            }
        }
        return Collections.unmodifiableMap(result);
    }
}
