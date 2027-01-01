package pers.neige.engine.client.evaluator;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.script.Bindings;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ClientScriptContext;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.node.impl.PlayerParser;
import pers.neige.engine.common.nbt.ItemNodeQuery;
import org.jetbrains.annotations.Nullable;

/** Runtime values visible to client-side Evaluators and Nodes. */
@Getter
public final class EvaluationContext {
    private final ActionContext.@Nullable Pointer pointer;
    private final @NonNull ClientGuiSession screen;
    private final @NonNull String componentId;
    private final @NonNull String actionId;
    private final @NonNull String value;
    private final @NonNull Map<String, Object> sectionCache;
    private final @Nullable Map<String, Object> localGlobal;
    // Cloned contexts share the same evaluation, even when they isolate section caches.
    @Getter(lombok.AccessLevel.NONE) private final @NonNull EvaluationContext origin;
    @Getter(lombok.AccessLevel.NONE) private int itemTextReads;

    public EvaluationContext(@NonNull ClientGuiSession screen, @Nullable String componentId,
                             @Nullable String actionId, @Nullable String value) {
        this(screen, componentId, actionId, value, screen.evaluatorSectionCache(), null, null, null);
    }

    public EvaluationContext(@NonNull ActionContext context) {
        this(context.screen(), context.componentId(), context.actionId(), context.value(),
            context.getPointer() == null ? context.screen().evaluatorSectionCache() : context.getPointer().getSectionCache(),
            null, null, context.getPointer());
    }

    private EvaluationContext(@NonNull ClientGuiSession screen, @Nullable String componentId,
                              @Nullable String actionId, @Nullable String value,
                              @NonNull Map<String, Object> sectionCache, @Nullable Map<String, Object> localGlobal,
                              @Nullable EvaluationContext origin, ActionContext.@Nullable Pointer pointer) {
        this.origin = origin == null ? this : origin;
        this.pointer = pointer;
        this.screen = screen;
        this.componentId = componentId == null ? "" : componentId;
        this.actionId = actionId == null ? "" : actionId;
        this.value = value == null ? "" : value;
        this.sectionCache = sectionCache;
        this.localGlobal = localGlobal;
    }

    @NonNull
    public ClientGuiSession screen() {
        return screen;
    }

    @NonNull
    public String componentId() {
        return componentId;
    }

    @NonNull
    public String actionId() {
        return actionId;
    }

    @NonNull
    public String value() {
        return value;
    }

    @NonNull
    public Map<String, Object> variables() {
        return screen.evaluatorVariables();
    }

    @NonNull
    public Map<String, Object> global() {
        return localGlobal == null ? screen.evaluatorGlobal() : localGlobal;
    }

    @NonNull
    public Map<String, Object> sections() {
        return screen.evaluatorSections();
    }

    @NonNull
    public Map<String, Object> sectionCache() {
        return sectionCache;
    }

    public @NonNull String itemValue(boolean component, @Nullable String expression) {
        return ItemNodeQuery.resolve(component, expression, query -> {
            // Only a list count is generated locally and safe to embed in a formula.
            if (!query.size()) origin.itemTextReads++;
            return screen.tooltipValue(query);
        });
    }

    public int itemTextReads() { return origin.itemTextReads; }

    /** An item can have a player-supplied name containing angle brackets. */
    public @Nullable String tooltipText(@Nullable String key) {
        if (!("tooltip-name".equals(key) || "tooltip-item".equals(key)) || !screen.hasTooltipVariables()) return null;
        origin.itemTextReads++;
        return screen.resolveClientValue(key);
    }

    /**
     * Creates the equivalent of NeigeItems' cloned ActionContext with an isolated
     * section cache. Inherit nodes use this so evaluating a template cannot poison
     * the caller's private-section cache.
     */
    @NonNull
    public EvaluationContext withSectionCache(@Nullable Map<String, Object> cache) {
        return new EvaluationContext(screen, componentId, actionId, value,
            cache == null ? new LinkedHashMap<>() : cache, localGlobal, origin, pointer);
    }

    /** Arguments take precedence over same-named private sections and never enter the GUI cache. */
    public @NonNull EvaluationContext withArguments(@NonNull Map<String, Object> args) {
        return new EvaluationContext(screen, componentId, actionId, value,
            new LinkedHashMap<>(args), new LinkedHashMap<>(args), origin, pointer);
    }

    @Nullable
    public Object variable(@Nullable String key) {
        if (key == null) return null;
        val variables = variables();
        if (variables.containsKey(key)) return variables.get(key);
        if (key.startsWith("global.")) return global().get(key.substring("global.".length()));
        return global().get(key);
    }

    @Nullable
    public Object section(@Nullable String key) {
        return key == null ? null : sections().get(key);
    }

    public void putGlobal(@Nullable String key, @Nullable Object value) {
        if (key != null && !key.isEmpty()) {
            global().put(key, value);
            if (localGlobal == null) screen.invalidateEvaluators();
        }
    }

    /** Bindings intentionally expose only client-safe objects. */
    @NonNull
    public Bindings bindings() {
        val variables = new LinkedHashMap<String, Object>(variables());
        return new ClientScriptContext(screen.guiId(), componentId, actionId, value, variables, global(), null)
            .bindings(PlayerParser.currentView());
    }
}
