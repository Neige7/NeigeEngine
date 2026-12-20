package pers.neige.engine.gui;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.Setter;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiRefreshData;
import pers.neige.neigeitems.action.Action;

/** Server-side GUI component model and action bindings. */
@Getter
@RequiredArgsConstructor
public final class GuiComponent {
    @NonNull public final String id;
    @NonNull public final String parent;
    @NonNull public final String type;
    @NonNull public final Object x;
    @NonNull public final Object y;
    @NonNull public final Object width;
    @NonNull public final Object height;
    @NonNull public final Object text;
    @NonNull public final Object color;
    @NonNull public final Object endColor;
    @NonNull public final Object hoverColor;
    @NonNull public final Object checkedColor;
    @NonNull public final Object uncheckedColor;
    @NonNull public final Object path;
    @NonNull public final Object frames;
    @NonNull public final Object item;
    @NonNull public final Object count;
    @NonNull public final Object identifier;
    @NonNull public final Object interact;
    @NonNull public final Object itemSize;
    @NonNull public final Object checked;
    @NonNull public final Object group;
    @NonNull public final Object groupUncheckable;
    @NonNull public final Object scrollStep;
    @NonNull public final Object cycle;
    @NonNull public final Object hz;
    @NonNull public final Object loop;
    @NonNull public final Object autoplay;
    @NonNull public final Object imageReplacements;
    @NonNull public final Object entity;
    @NonNull public final Object entityType;
    @NonNull public final Object entityPlayer;
    @NonNull public final Object displayName;
    @NonNull public final Object entityScale;
    @NonNull public final Object entityYaw;
    @NonNull public final Object entityPitch;
    @NonNull public final Object followMouse;
    @NonNull public final Object hideName;
    @Setter @Nullable private Object swallow;
    private final @NonNull Map<String, Object> style = new LinkedHashMap<>();
    @Nullable public final GuiRefreshData refresh;
    @NonNull public final Map<String, Action> actions;
    @NonNull public final Map<String, List<Object>> clientActions;

    @NonNull
    public GuiComponentData toData() {
        return toData(false);
    }

    public @NonNull GuiComponentData toData(boolean requireExplicitActions) {
        val values = new LinkedHashMap<String, Object>();
        values.put("x", x);
        values.put("y", y);
        values.put("width", width);
        values.put("height", height);
        values.put("text", text);
        values.put("color", color);
        values.put("end-color", endColor);
        values.put("hover-color", hoverColor);
        values.put("checked-color", checkedColor);
        values.put("unchecked-color", uncheckedColor);
        values.put("path", path);
        values.put("frames", frames);
        values.put("item", item);
        values.put("count", count);
        values.put("identifier", identifier);
        values.put("interact", interact);
        values.put("item-size", itemSize);
        values.put("checked", checked);
        values.put("group", group);
        values.put("group-uncheckable", groupUncheckable);
        values.put("scroll-step", scrollStep);
        values.put("cycle", cycle);
        values.put("hz", hz);
        values.put("loop", loop);
        values.put("autoplay", autoplay);
        values.put("image-replacements", imageReplacements);
        values.put("entity", entity);
        values.put("entity-type", entityType);
        values.put("entity-player", entityPlayer);
        values.put("display-name", displayName);
        values.put("entity-scale", entityScale);
        values.put("entity-yaw", entityYaw);
        values.put("entity-pitch", entityPitch);
        values.put("follow-mouse", followMouse);
        values.put("hide-name", hideName);
        if (swallow != null) values.put("swallow", swallow);
        values.putAll(style);
        val serverActions = actions.isEmpty() && clientActions.isEmpty() && !requireExplicitActions
            ? null : new java.util.ArrayList<>(actions.keySet());
        return new GuiComponentData(id, parent, type, values, serverActions, clientActions, refresh);
    }
}
