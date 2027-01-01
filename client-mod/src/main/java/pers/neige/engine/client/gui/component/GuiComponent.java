package pers.neige.engine.client.gui.component;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.function.Supplier;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.Evaluator;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.common.gui.GuiRefreshData;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/**
 * Common definition and evaluator state for one client GUI component.
 * Rendering is deliberately delegated to concrete component implementations.
 */
@Getter
public abstract class GuiComponent {
    private final @NonNull String id;
    private final @NonNull String parent;
    private final @NonNull String type;
    private final @NonNull Evaluator<Integer> x;
    private final @NonNull Evaluator<Integer> y;
    private final @NonNull Evaluator<Integer> width;
    private final @NonNull Evaluator<Integer> height;
    private final @NonNull Evaluator<String> text;
    private final @NonNull Evaluator<Integer> color;
    private final @NonNull Evaluator<Integer> endColor;
    private final @NonNull Evaluator<Integer> hoverColor;
    private final @NonNull Evaluator<Integer> checkedColor;
    private final @NonNull Evaluator<Integer> uncheckedColor;
    private final @NonNull Evaluator<String> path;
    private final @NonNull Evaluator<List<String>> frames;
    private final @NonNull Evaluator<String> item;
    private final @NonNull Evaluator<Integer> count;
    private final @NonNull Evaluator<String> identifier;
    private final @NonNull Evaluator<Boolean> interact;
    private final @NonNull Evaluator<Integer> itemSize;
    private final @NonNull Evaluator<Boolean> checked;
    private final @NonNull Evaluator<String> group;
    private final @NonNull Evaluator<Boolean> groupUncheckable;
    private final @NonNull Evaluator<Integer> scrollStep;
    private final @NonNull Evaluator<Integer> cycle;
    private final @NonNull Evaluator<Integer> hz;
    private final @NonNull Evaluator<Boolean> loop;
    private final @NonNull Evaluator<Boolean> autoplay;
    private final @NonNull Evaluator<?> imageReplacements;
    private final @NonNull Evaluator<String> entity;
    private final @NonNull Evaluator<String> entityType;
    private final @NonNull Evaluator<String> entityPlayer;
    private final @NonNull Evaluator<String> displayName;
    private final @NonNull Evaluator<Integer> entityScale;
    private final @NonNull Evaluator<Integer> entityYaw;
    private final @NonNull Evaluator<Integer> entityPitch;
    private final @NonNull Evaluator<Boolean> followMouse;
    private final @NonNull Evaluator<Boolean> hideName;
    private final @Nullable Evaluator<Boolean> swallow;
    private final @Nullable CellLayout layout;
    private final @Nullable GuiFill fill, hoverFill, checkedFill;
    private int fillFrames, fillColor;
    private @NonNull String fillState = "";
    private final @NonNull Set<String> serverActions;
    private final boolean serverActionsDeclared;
    private final @NonNull Map<String, List<Action>> clientActions;
    private final @Nullable GuiRefreshData refresh;
    private final @Nullable ResourceText resourceText;
    private final @Nullable WidgetFont widgetFont;
    private final boolean objectHasRefresh;

    protected GuiComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime,
                           @NonNull ActionManager actions) {
        id = stringValue(object, "id", "");
        parent = stringValue(object, "parent", "");
        type = stringValue(object, "type", "label");
        resourceText = (object.has("font") || object.has("align") || object.has("wrap") || object.has("clip")
            || object.has("font-scale") || object.has("ui-text")
            || "label".equals(type) && (ResourceText.enabled(object, "fit-width") || object.has("shadow")))
            && ("label".equals(type) || "button".equals(type) || "checkbox".equals(type))
            ? new ResourceText(object, runtime, "button".equals(type)) : null;
        widgetFont = object.has("font") && ("input".equals(type) || "textbox".equals(type) || "textarea".equals(type)
            || "label".equals(type) && object.has("image-replacements"))
            ? new WidgetFont(runtime, jsonValue(object, "font", "minecraft:default")) : null;
        layout = CellLayout.parse(object);
        fill = GuiFill.parse(object.get("fill"));
        hoverFill = GuiFill.parse(object.get("hover-fill"));
        checkedFill = GuiFill.parse(object.get("checked-fill"));
        x = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "x", 0));
        y = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "y", 0));
        width = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "width", 0));
        height = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "height", 0));
        text = EvaluatorFactory.create(runtime, String.class, jsonValue(object, "text", ""));
        val colorValue = jsonValue(object, "color", 0xFFFFFF);
        color = EvaluatorFactory.create(runtime, Integer.class, colorValue);
        endColor = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "end-color", colorValue));
        hoverColor = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "hover-color", 0xFF6B6B6B));
        checkedColor = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "checked-color", 0xFF4A7A4A));
        uncheckedColor = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "unchecked-color", 0xFF404040));
        path = EvaluatorFactory.create(runtime, String.class, jsonValue(object, "path", ""));
        frames = EvaluatorFactory.list(runtime, String.class, jsonValue(object, "frames", List.of()));
        item = EvaluatorFactory.create(runtime, String.class,
            jsonValue(object, "item", "minecraft:air"));
        count = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "count", 1));
        identifier = EvaluatorFactory.create(runtime, String.class,
            jsonValue(object, "identifier", ""));
        interact = EvaluatorFactory.create(runtime, Boolean.class,
            jsonValue(object, "interact", true));
        itemSize = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "item-size", 16));
        checked = EvaluatorFactory.create(runtime, Boolean.class,
            jsonValue(object, "checked", false));
        group = EvaluatorFactory.create(runtime, String.class, jsonValue(object, "group", ""));
        groupUncheckable = EvaluatorFactory.create(runtime, Boolean.class,
            jsonValue(object, "group-uncheckable", true));
        scrollStep = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "scroll-step", 10));
        cycle = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "cycle", -1));
        hz = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "hz", 50));
        loop = EvaluatorFactory.create(runtime, Boolean.class, jsonValue(object, "loop", true));
        autoplay = EvaluatorFactory.create(runtime, Boolean.class, jsonValue(object, "autoplay", true));
        imageReplacements = EvaluatorFactory.create(runtime, Map.class,
            jsonValue(object, "image-replacements", Map.of()));
        entity = EvaluatorFactory.create(runtime, String.class, jsonValue(object, "entity", "self"));
        entityType = EvaluatorFactory.create(runtime, String.class,
            jsonValue(object, "entity-type", "minecraft:pig"));
        entityPlayer = EvaluatorFactory.create(runtime, String.class,
            jsonValue(object, "entity-player", ""));
        displayName = EvaluatorFactory.create(runtime, String.class,
            jsonValue(object, "display-name", ""));
        entityScale = EvaluatorFactory.create(runtime, Integer.class,
            jsonValue(object, "entity-scale", 30));
        entityYaw = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "entity-yaw", 0));
        entityPitch = EvaluatorFactory.create(runtime, Integer.class, jsonValue(object, "entity-pitch", 0));
        followMouse = EvaluatorFactory.create(runtime, Boolean.class,
            jsonValue(object, "follow-mouse", true));
        hideName = EvaluatorFactory.create(runtime, Boolean.class, jsonValue(object, "hide-name", false));
        swallow = switch (type) {
            case "texture", "color", "gif", "animated-gif", "frame", "video", "mp4", "label",
                 "entity", "entity-view", "ev", "item" -> object.has("swallow")
                ? EvaluatorFactory.create(runtime, Boolean.class, jsonValue(object, "swallow", false)) : null;
            default -> null;
        };
        serverActionsDeclared = object.has("server-actions");
        serverActions = readServerActions(object);
        clientActions = readActions(object, actions::compileObjects);
        objectHasRefresh = object.has("refresh");
        refresh = GuiRefreshData.fromObject(jsonValue(object, "refresh", null));
    }

    public abstract void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                                @NonNull GuiBounds bounds, int mouseX, int mouseY);

    public @NonNull String id() { return id; }

    public @NonNull String parent() { return parent; }
    public @Nullable CellLayout layout() { return layout; }
    public int fillFrames() { return fillFrames; }

    protected final boolean drawText(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                                     @NonNull GuiBounds bounds, @NonNull String value, int color) {
        if (resourceText == null) return false;
        resourceText.draw(context, this, graphics, bounds, value, color);
        return true;
    }

    /** The line renderer draws premeasured image and text runs at local (0, 0). */
    protected final void drawInlineLines(@NonNull GuiGraphicsExtractor graphics, @NonNull GuiBounds bounds,
                                         @NonNull Font font, int[] widths,
                                         @NonNull java.util.function.BiConsumer<Integer, Boolean> draw) {
        if (resourceText != null) resourceText.drawInline(graphics, bounds, font, widths, draw);
    }

    public void appendTextState(@NonNull StringBuilder result) {
        if (resourceText != null) resourceText.appendState(result);
    }
    public int fillColor() { return fillColor; }
    public @NonNull String fillState() { return fillState; }

    protected boolean paint(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                            @NonNull GuiBounds bounds, boolean hover, boolean checked) {
        val style = hover && hoverFill != null ? hoverFill : checked && checkedFill != null ? checkedFill : fill;
        if (style == null) {
            fillState = "";
            return false;
        }
        int start = style.color(context.animationTicks());
        val spans = style.spans(bounds.width(), bounds.height());
        for (val span : spans) {
            int x = bounds.x() + span.x(), y = bounds.y() + span.y();
            int top = context.applyAlpha(this, style.at(start, span.y(), bounds.height()));
            int bottom = context.applyAlpha(this, style.at(start, span.y() + span.height(), bounds.height()));
            if (top == bottom) graphics.fill(x, y, x + span.width(), y + span.height(), top);
            else graphics.fillGradient(x, y, x + span.width(), y + span.height(), top, bottom);
        }
        fillState = style == hoverFill ? "hover" : style == checkedFill ? "checked" : "default";
        fillColor = start;
        if (!spans.isEmpty()) fillFrames++;
        return true;
    }

    public @NonNull String type() { return type; }

    public int x(@NonNull GuiComponentContext context) {
        return cached(context, "x", () -> x.getOrDefault(context.evaluationContext(this), 0));
    }

    public int y(@NonNull GuiComponentContext context) {
        return cached(context, "y", () -> y.getOrDefault(context.evaluationContext(this), 0));
    }

    public int width(@NonNull GuiComponentContext context) {
        return cached(context, "width", () -> width.getOrDefault(context.evaluationContext(this), 0));
    }

    public int height(@NonNull GuiComponentContext context) {
        return cached(context, "height", () -> height.getOrDefault(context.evaluationContext(this), 0));
    }

    public @NonNull String text(@NonNull GuiComponentContext context) {
        return cached(context, "text", () -> text.getOrDefault(context.evaluationContext(this), ""));
    }

    public int color(@NonNull GuiComponentContext context) {
        return cached(context, "color", () -> color.getOrDefault(context.evaluationContext(this), 0xFFFFFF));
    }

    public int endColor(@NonNull GuiComponentContext context) {
        return cached(context, "end-color", () -> endColor.getOrDefault(context.evaluationContext(this), color(context)));
    }

    public int hoverColor(@NonNull GuiComponentContext context) {
        return cached(context, "hover-color", () -> hoverColor.getOrDefault(context.evaluationContext(this), 0xFF6B6B6B));
    }

    public int checkedColor(@NonNull GuiComponentContext context) {
        return cached(context, "checked-color", () -> checkedColor.getOrDefault(context.evaluationContext(this), 0xFF4A7A4A));
    }

    public int uncheckedColor(@NonNull GuiComponentContext context) {
        return cached(context, "unchecked-color", () -> uncheckedColor.getOrDefault(context.evaluationContext(this), 0xFF404040));
    }

    public @NonNull String path(@NonNull GuiComponentContext context) {
        return cached(context, "path", () -> path.getOrDefault(context.evaluationContext(this), ""));
    }

    public @NonNull List<String> frames(@NonNull GuiComponentContext context) {
        val value = cached(context, "frames", () -> frames.getOrDefault(context.evaluationContext(this), List.of()));
        return value == null ? List.of() : value;
    }

    public @NonNull String item(@NonNull GuiComponentContext context) {
        return cached(context, "item", () -> item.getOrDefault(context.evaluationContext(this), "minecraft:air"));
    }

    public int count(@NonNull GuiComponentContext context) {
        return cached(context, "count", () -> count.getOrDefault(context.evaluationContext(this), 1));
    }

    public @NonNull String identifier(@NonNull GuiComponentContext context) {
        return cached(context, "identifier", () -> identifier.getOrDefault(context.evaluationContext(this), ""));
    }

    public boolean interact(@NonNull GuiComponentContext context) {
        return cached(context, "interact", () -> interact.getOrDefault(context.evaluationContext(this), true));
    }

    public int itemSize(@NonNull GuiComponentContext context) {
        return cached(context, "item-size", () -> itemSize.getOrDefault(context.evaluationContext(this), 16));
    }

    public boolean checked(@NonNull EvaluationContext context) {
        return checked.getOrDefault(context, false);
    }

    public @NonNull String group(@NonNull GuiComponentContext context) {
        return cached(context, "group", () -> group.getOrDefault(context.evaluationContext(this), ""));
    }

    public boolean groupUncheckable(@NonNull GuiComponentContext context) {
        return cached(context, "group-uncheckable", () -> groupUncheckable.getOrDefault(context.evaluationContext(this), true));
    }

    public int scrollStep(@NonNull GuiComponentContext context) {
        return cached(context, "scroll-step", () -> scrollStep.getOrDefault(context.evaluationContext(this), 10));
    }

    public int cycle(@NonNull GuiComponentContext context) {
        return cached(context, "cycle", () -> cycle.getOrDefault(context.evaluationContext(this), -1));
    }

    public int hz(@NonNull GuiComponentContext context) {
        return cached(context, "hz", () -> hz.getOrDefault(context.evaluationContext(this), 50));
    }

    public boolean loop(@NonNull GuiComponentContext context) {
        return cached(context, "loop", () -> loop.getOrDefault(context.evaluationContext(this), true));
    }

    public boolean autoplay(@NonNull GuiComponentContext context) {
        return cached(context, "autoplay", () -> autoplay.getOrDefault(context.evaluationContext(this), true));
    }

    @SuppressWarnings("unchecked")
    public @NonNull Map<String, Object> imageReplacements(@NonNull GuiComponentContext context) {
        val raw = cached(context, "image-replacements",
            () -> imageReplacements.get(context.evaluationContext(this)));
        if (!(raw instanceof Map<?, ?> value)) return Map.of();
        val result = new LinkedHashMap<String, Object>();
        for (Map.Entry<?, ?> entry : value.entrySet()) result.put(String.valueOf(entry.getKey()), entry.getValue());
        return result;
    }

    public @NonNull String entity(@NonNull GuiComponentContext context) {
        return cached(context, "entity", () -> entity.getOrDefault(context.evaluationContext(this), "self"));
    }

    public @NonNull String entityType(@NonNull GuiComponentContext context) {
        return cached(context, "entity-type", () -> entityType.getOrDefault(context.evaluationContext(this), "minecraft:pig"));
    }

    public @NonNull String entityPlayer(@NonNull GuiComponentContext context) {
        return cached(context, "entity-player", () -> entityPlayer.getOrDefault(context.evaluationContext(this), ""));
    }

    public @NonNull String displayName(@NonNull GuiComponentContext context) {
        return cached(context, "display-name", () -> displayName.getOrDefault(context.evaluationContext(this), ""));
    }

    public int entityScale(@NonNull GuiComponentContext context) {
        return cached(context, "entity-scale", () -> entityScale.getOrDefault(context.evaluationContext(this), 30));
    }

    public int entityYaw(@NonNull GuiComponentContext context) {
        return cached(context, "entity-yaw", () -> entityYaw.getOrDefault(context.evaluationContext(this), 0));
    }

    public int entityPitch(@NonNull GuiComponentContext context) {
        return cached(context, "entity-pitch", () -> entityPitch.getOrDefault(context.evaluationContext(this), 0));
    }

    public boolean followMouse(@NonNull GuiComponentContext context) {
        return cached(context, "follow-mouse", () -> followMouse.getOrDefault(context.evaluationContext(this), true));
    }

    public boolean hideName(@NonNull GuiComponentContext context) {
        return cached(context, "hide-name", () -> hideName.getOrDefault(context.evaluationContext(this), false));
    }

    public @NonNull Map<String, List<Action>> clientActions() { return clientActions; }

    /** Component policy; the session policy is used when this value is absent. */
    public @Nullable GuiRefreshData refresh() {
        return objectHasRefresh ? refresh : null;
    }

    /** Returns whether this component may send the action to the server. */
    public boolean serverActionEnabled(@NonNull String action) {
        // Legacy components can omit server-actions. A new gesture must always be explicitly bound.
        return (!serverActionsDeclared && swallow == null && !"middle".equals(action)) || serverActions.contains(action);
    }

    public boolean acceptsPointer(@NonNull GuiComponentContext context) {
        return swallow == null ? isInteractive()
            : cached(context, "swallow", () -> swallow.getOrDefault(context.evaluationContext(this), false));
    }

    /** Components with local actions remain clickable even when their type is custom. */
    public boolean isInteractive() { return serverActionsDeclared || !clientActions.isEmpty(); }

    private <T> @Nullable T cached(@NonNull GuiComponentContext context, @NonNull String key,
                                   @NonNull Supplier<T> supplier) {
        return context.cachedValue(this, key, supplier);
    }

    public static @Nullable Object jsonValue(@NonNull JsonObject object, @NonNull String key,
                                             @Nullable Object fallback) {
        val value = object.get(key);
        return value == null || value.isJsonNull() ? fallback : EvaluatorFactory.javaValue(value);
    }

    public static @Nullable String stringValue(@NonNull JsonObject object, @NonNull String key,
                                               @Nullable String fallback) {
        val value = jsonValue(object, key, fallback);
        return value == null ? fallback : String.valueOf(value);
    }

    private static @NonNull Map<String, List<Action>> readActions(@NonNull JsonObject object,
                                                                   @NonNull Function<List<?>, List<Action>> compiler) {
        val actions = new LinkedHashMap<String, List<Action>>();
        val element = object.get("client-actions");
        if (element == null || !element.isJsonObject()) return actions;
        for (Map.Entry<String, JsonElement> entry : element.getAsJsonObject().entrySet()) {
            if (!entry.getValue().isJsonArray()) continue;
            val sources = new ArrayList<Object>();
            for (JsonElement source : entry.getValue().getAsJsonArray()) {
                sources.add(EvaluatorFactory.javaValue(source));
            }
            actions.put(entry.getKey(), compiler.apply(sources));
        }
        return actions;
    }

    private static @NonNull Set<String> readServerActions(@NonNull JsonObject object) {
        val actions = new LinkedHashSet<String>();
        val element = object.get("server-actions");
        if (element == null || !element.isJsonArray()) return actions;
        for (JsonElement value : element.getAsJsonArray()) {
            if (value.isJsonPrimitive()) actions.add(value.getAsString());
        }
        return actions;
    }
}
