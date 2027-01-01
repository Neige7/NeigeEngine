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

/** Complete GUI definition shared by the Paper/Folia plugin and client mod. */
@Getter
public final class GuiData {
    public static final @NonNull String WIRE_VERSION = "1";
    @NonNull
    private final String id;
    @NonNull
    private final Object title;
    private final @Nullable Object titleFont;
    @NonNull
    private final Object width;
    @NonNull
    private final Object height;
    @NonNull
    private final Object background;
    private final boolean backdrop;
    private final @NonNull String closeKey;
    @NonNull
    private final Map<String, String> variables;
    @NonNull
    private final Map<String, Object> sections;
    @NonNull
    private final List<GuiComponentData> components;
    @Nullable
    private final GuiOverlayData overlay;
    @NonNull
    private final Map<String, GuiSlotData> slotStates;
    @NonNull
    private final GuiTargetData target;
    @NonNull
    private final GuiRefreshData refresh;
    @NonNull
    private final String sessionId;
    private final @NonNull Map<String, List<Object>> clientActions;

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                   @Nullable Object background, @Nullable Map<String, String> variables,
                   @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                   @Nullable GuiOverlayData overlay) {
        this(id, title, width, height, background, variables, sections, components, overlay, Map.of(),
            GuiTargetData.DEFAULT, GuiRefreshData.DEFAULT, "", Map.of());
    }

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                   @Nullable Object background, @Nullable Map<String, String> variables,
                   @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                   @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates) {
        this(id, title, width, height, background, variables, sections, components, overlay, slotStates,
            GuiTargetData.DEFAULT, GuiRefreshData.DEFAULT, "", Map.of());
    }

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                   @Nullable Object background, @Nullable Map<String, String> variables,
                   @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                   @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates,
                   @Nullable GuiTargetData target, @Nullable GuiRefreshData refresh) {
        this(id, title, width, height, background, variables, sections, components, overlay, slotStates,
            target, refresh, "", Map.of());
    }

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                    @Nullable Object background, @Nullable Map<String, String> variables,
                    @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                    @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates,
                    @Nullable GuiTargetData target, @Nullable GuiRefreshData refresh,
                    @Nullable String sessionId, @Nullable Map<String, List<Object>> clientActions) {
        this(id, title, width, height, background, variables, sections, components, overlay, slotStates,
            target, refresh, sessionId, clientActions, null);
    }

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                   @Nullable Object background, @Nullable Map<String, String> variables,
                   @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                   @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates,
                   @Nullable GuiTargetData target, @Nullable GuiRefreshData refresh,
                   @Nullable String sessionId, @Nullable Map<String, List<Object>> clientActions, @Nullable Object titleFont) {
        this(id, title, width, height, background, variables, sections, components, overlay, slotStates,
            target, refresh, sessionId, clientActions, titleFont, true, "");
    }

    public GuiData(@Nullable String id, @Nullable Object title, @Nullable Object width, @Nullable Object height,
                   @Nullable Object background, @Nullable Map<String, String> variables,
                   @Nullable Map<String, Object> sections, @Nullable List<GuiComponentData> components,
                   @Nullable GuiOverlayData overlay, @Nullable Map<String, GuiSlotData> slotStates,
                   @Nullable GuiTargetData target, @Nullable GuiRefreshData refresh,
                   @Nullable String sessionId, @Nullable Map<String, List<Object>> clientActions,
                   @Nullable Object titleFont, boolean backdrop, @Nullable String closeKey) {
        this.backdrop = backdrop;
        this.closeKey = closeKey == null ? "" : closeKey.trim();
        this.id = id == null ? "" : id;
        this.title = title == null ? this.id : title;
        this.titleFont = titleFont;
        this.width = width == null ? 320 : width;
        this.height = height == null ? 180 : height;
        this.background = background == null ? 0xCC202020 : background;
        this.variables = copyVariables(variables);
        this.sections = copyMap(sections);
        this.components = components == null ? List.of() : List.copyOf(components);
        this.overlay = overlay;
        this.slotStates = slotStates == null ? Map.of() : Map.copyOf(slotStates);
        this.target = target == null ? GuiTargetData.DEFAULT : target;
        this.refresh = refresh == null ? GuiRefreshData.DEFAULT : refresh;
        this.sessionId = sessionId == null ? "" : sessionId;
        this.clientActions = GuiComponentData.copyActions(clientActions);
    }

    @NonNull
    public static GuiData fromNbt(@NonNull NbtCompound tag) {
        val variables = new LinkedHashMap<String, String>();
        val variableTag = tag.getCompound("variables");
        if (variableTag != null) {
            for (Map.Entry<String, NbtTag> entry : variableTag.values().entrySet()) {
                variables.put(entry.getKey(), entry.getValue().asString(""));
            }
        }
        val sections = new LinkedHashMap<String, Object>();
        val sectionTag = tag.getCompound("sections");
        if (sectionTag != null) sections.putAll(sectionTag.toJava());
        val components = new ArrayList<GuiComponentData>();
        val componentList = tag.getList("components");
        if (componentList != null) {
            for (NbtTag value : componentList.values()) {
                if (value.type() == NbtTag.Type.COMPOUND) {
                    components.add(GuiComponentData.fromNbt((NbtCompound) value.value()));
                }
            }
        }
        val overlayTag = tag.getCompound("overlay");
        val targetTag = tag.getCompound("target");
        val refreshTag = tag.getCompound("refresh");
        val slotStates = new LinkedHashMap<String, GuiSlotData>();
        val slotTag = tag.getCompound("slots");
        if (slotTag != null) {
            for (Map.Entry<String, NbtTag> entry : slotTag.values().entrySet()) {
                if (entry.getValue().type() == NbtTag.Type.COMPOUND) {
                    slotStates.put(entry.getKey(), GuiSlotData.fromNbt((NbtCompound) entry.getValue().value()));
                }
            }
        }
        return new GuiData(tag.getString("id", ""),
            tag.get("title") == null ? tag.getString("id", "") : tag.get("title").toJava(),
            tag.get("width") == null ? 320 : tag.get("width").toJava(),
            tag.get("height") == null ? 180 : tag.get("height").toJava(),
            tag.get("background") == null ? 0xCC202020 : tag.get("background").toJava(),
            variables, sections, components, overlayTag == null ? null : GuiOverlayData.fromNbt(overlayTag), slotStates,
            GuiTargetData.fromNbt(targetTag), GuiRefreshData.fromNbt(refreshTag), tag.getString("session", ""),
            GuiComponentData.readActions(tag), tag.get("title-font") == null ? null : tag.get("title-font").toJava(),
            tag.getBoolean("backdrop", true), tag.getString("close-key", ""));
    }

    @NonNull
    public NbtCompound toNbt() {
        val tag = new NbtCompound().putString("version", WIRE_VERSION).putString("id", id);
        if (!sessionId.isBlank()) tag.putString("session", sessionId);
        if (!clientActions.isEmpty()) tag.putCompound("client-actions", NbtCompound.fromMap(clientActions));
        if (!java.util.Objects.equals(title, id)) tag.put("title", title);
        if (titleFont != null) tag.put("title-font", titleFont);
        if (!NbtTag.equivalent(width, 320)) tag.put("width", width);
        if (!NbtTag.equivalent(height, 180)) tag.put("height", height);
        if (!NbtTag.equivalent(background, 0xCC202020)) tag.put("background", background);
        if (!backdrop) tag.putBoolean("backdrop", false);
        if (!closeKey.isEmpty()) tag.putString("close-key", closeKey);
        if (!variables.isEmpty()) {
            val variableTag = new NbtCompound();
            for (Map.Entry<String, String> entry : variables.entrySet()) variableTag.putString(entry.getKey(), entry.getValue());
            tag.putCompound("variables", variableTag);
        }
        if (!sections.isEmpty()) tag.putCompound("sections", NbtCompound.fromMap(sections));
        if (!components.isEmpty()) {
            val componentList = new NbtList();
            for (GuiComponentData component : components) componentList.addTag(NbtTag.compound(component.toNbt()));
            tag.putList("components", componentList);
        }
        if (overlay != null) tag.putCompound("overlay", overlay.toNbt());
        if (target.active()) tag.putCompound("target", target.toNbt());
        if (!refresh.isDefault()) tag.putCompound("refresh", refresh.toNbt());
        if (!slotStates.isEmpty()) {
            val slotTag = new NbtCompound();
            for (Map.Entry<String, GuiSlotData> entry : slotStates.entrySet()) {
                slotTag.putCompound(entry.getKey(), entry.getValue().toNbt());
            }
            tag.putCompound("slots", slotTag);
        }
        return tag;
    }

    @NonNull
    public String id() { return id; }

    @NonNull
    public Object title() { return title; }

    @NonNull
    public Object width() { return width; }

    @NonNull
    public Object height() { return height; }

    @NonNull
    public Object background() { return background; }

    @NonNull
    public Map<String, String> variables() { return variables; }

    @NonNull
    public Map<String, Object> sections() { return sections; }

    @NonNull
    public List<GuiComponentData> components() { return components; }

    @Nullable
    public GuiOverlayData overlay() { return overlay; }

    @NonNull
    public Map<String, GuiSlotData> slotStates() { return slotStates; }

    @NonNull
    public GuiTargetData target() { return target; }

    @NonNull
    public GuiRefreshData refresh() { return refresh; }

    @NonNull
    public String sessionId() { return sessionId; }

    @NonNull
    private static Map<String, String> copyVariables(@Nullable Map<String, String> source) {
        val result = new LinkedHashMap<String, String>();
        if (source != null) result.putAll(source);
        return Collections.unmodifiableMap(result);
    }

    @NonNull
    private static Map<String, Object> copyMap(@Nullable Map<String, Object> source) {
        val result = new LinkedHashMap<String, Object>();
        if (source != null) result.putAll(source);
        return Collections.unmodifiableMap(result);
    }
}
