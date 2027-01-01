package pers.neige.engine.client.gui.component;

import com.google.gson.JsonObject;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonNull;
import com.google.gson.JsonPrimitive;
import java.util.Map;
import lombok.AccessLevel;
import lombok.NoArgsConstructor;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.impl.ButtonComponent;
import pers.neige.engine.client.gui.component.impl.CanvasComponent;
import pers.neige.engine.client.gui.component.impl.CheckboxComponent;
import pers.neige.engine.client.gui.component.impl.ColorComponent;
import pers.neige.engine.client.gui.component.impl.FrameComponent;
import pers.neige.engine.client.gui.component.impl.GifComponent;
import pers.neige.engine.client.gui.component.impl.InputComponent;
import pers.neige.engine.client.gui.component.impl.ItemComponent;
import pers.neige.engine.client.gui.component.impl.LabelComponent;
import pers.neige.engine.client.gui.component.impl.EntityComponent;
import pers.neige.engine.client.gui.component.impl.ScrollComponent;
import pers.neige.engine.client.gui.component.impl.SlotComponent;
import pers.neige.engine.client.gui.component.impl.TextureComponent;
import pers.neige.engine.client.gui.component.impl.UnknownComponent;
import pers.neige.engine.client.gui.component.impl.VideoComponent;

/** Creates the concrete component implementation for a wire-format type. */
@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class GuiComponentFactory {

    public static @NonNull GuiComponent create(@NonNull JsonObject object, @NonNull ScriptRuntime runtime,
                                               @NonNull ActionManager actions) {
        val type = GuiComponent.stringValue(object, "type", "label").toLowerCase(java.util.Locale.ROOT);
        return switch (type) {
            case "texture" -> new TextureComponent(object, runtime, actions);
            case "color" -> new ColorComponent(object, runtime, actions);
            case "frame" -> new FrameComponent(object, runtime, actions);
            case "gif", "animated-gif" -> new GifComponent(object, runtime, actions);
            case "video", "mp4" -> new VideoComponent(object, runtime, actions);
            case "label" -> new LabelComponent(object, runtime, actions);
            case "button" -> new ButtonComponent(object, runtime, actions);
            case "checkbox" -> new CheckboxComponent(object, runtime, actions);
            case "slot" -> new SlotComponent(object, runtime, actions);
            case "item" -> new ItemComponent(object, runtime, actions);
            case "entity", "entity-view", "ev" -> new EntityComponent(object, runtime, actions);
            case "scroll" -> new ScrollComponent(object, runtime, actions);
            case "canvas" -> new CanvasComponent(object, runtime, actions);
            case "textbox", "input", "textarea" -> new InputComponent(object, runtime, actions);
            default -> new UnknownComponent(object, runtime, actions);
        };
    }

    /** Adapts the shared NBT-decoded model to the existing component implementations. */
    public static @NonNull GuiComponent create(@NonNull GuiComponentData data, @NonNull ScriptRuntime runtime,
                                               @NonNull ActionManager actions) {
        return create(data, runtime, actions, null);
    }

    public static @NonNull GuiComponent create(@NonNull GuiComponentData data, @NonNull ScriptRuntime runtime,
                                               @NonNull ActionManager actions, @Nullable Map<String, Object> text) {
        val object = new JsonObject();
        object.addProperty("id", data.id());
        object.addProperty("parent", data.parent());
        object.addProperty("type", data.type());
        for (Map.Entry<String, Object> entry : data.values().entrySet()) {
            object.add(entry.getKey(), jsonValue(entry.getValue()));
        }
        if (text != null && ("label".equals(data.type()) || "button".equals(data.type()) || "checkbox".equals(data.type()))) {
            if (!object.has("font") && text.get("default-font") != null) object.add("font", jsonValue(text.get("default-font")));
            if (!object.has("font-scale") && text.get("default-scale") != null) object.add("font-scale", jsonValue(text.get("default-scale")));
            if (!object.has("shadow") && text.get("default-shadow") != null) {
                object.add("shadow", jsonValue(text.get("default-shadow")));
                object.addProperty("ui-text", true);
            }
            if (text.get(data.id()) instanceof Map<?, ?> spec) {
                if (spec.get("scale") != null) object.add("font-scale", jsonValue(spec.get("scale")));
                for (String key : java.util.List.of("font", "font-scale", "shadow", "valign", "dx", "dy")) {
                    if (spec.get(key) != null) object.add(key, jsonValue(spec.get(key)));
                }
                object.addProperty("ui-text", true);
            }
        }
        if (!data.clientActions().isEmpty()) {
            val clientActions = new JsonObject();
            for (Map.Entry<String, java.util.List<Object>> entry : data.clientActions().entrySet()) {
                val values = new JsonArray();
                for (Object value : entry.getValue()) values.add(jsonValue(value));
                clientActions.add(entry.getKey(), values);
            }
            object.add("client-actions", clientActions);
        }
        if (data.serverActionsDeclared()) {
            JsonArray serverActions = new JsonArray();
            for (String action : data.serverActions()) serverActions.add(action);
            object.add("server-actions", serverActions);
        }
        if (data.refresh() != null) {
            object.add("refresh", jsonValue(data.refresh().toNbt().toJava()));
        }
        return create(object, runtime, actions);
    }

    private static @NonNull JsonElement jsonValue(@Nullable Object value) {
        if (value == null) return JsonNull.INSTANCE;
        if (value instanceof Map<?, ?> map) {
            val object = new JsonObject();
            for (Map.Entry<?, ?> entry : map.entrySet()) object.add(String.valueOf(entry.getKey()), jsonValue(entry.getValue()));
            return object;
        }
        if (value instanceof Iterable<?> iterable) {
            val array = new JsonArray();
            for (Object entry : iterable) array.add(jsonValue(entry));
            return array;
        }
        if (value instanceof Boolean booleanValue) return new JsonPrimitive(booleanValue);
        if (value instanceof Number number) return new JsonPrimitive(number);
        return new JsonPrimitive(String.valueOf(value));
    }
}
