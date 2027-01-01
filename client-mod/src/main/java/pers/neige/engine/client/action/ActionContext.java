package pers.neige.engine.client.action;

import java.util.LinkedHashMap;
import java.util.Map;
import javax.script.Bindings;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.client.node.impl.PlayerParser;
import lombok.Getter;
import lombok.NonNull;
import lombok.Setter;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Runtime context shared by client Actions, Evaluators, and Node parsing. */
@Getter
public final class ActionContext {
    /** Press state, also retained by delayed actions and post handlers. */
    @Getter
    public static final class Pointer {
        private final @NonNull String button;
        private final boolean shift;
        // Private sections can reference the press. Do not cache their answers in the session.
        private final @NonNull Map<String, Object> sectionCache = new LinkedHashMap<>();

        private Pointer(@NonNull String button, boolean shift) {
            this.button = button;
            this.shift = shift;
        }
    }

    private final @Nullable Pointer pointer;
    private final @NonNull ClientGuiSession screen;
    private final @NonNull String componentId;
    private final @NonNull String actionId;
    private final @NonNull String value;
    private final @NonNull ActionApi client;
    private final @Nullable ActionScope scope;
    private final @NonNull Map<String, Object> global;
    @Setter
    private boolean sync = true;

    public ActionContext(@NonNull ClientGuiSession screen, @Nullable String componentId,
                         @Nullable String actionId, @Nullable String value) {
        this(screen, componentId, actionId, value, null);
    }

    public ActionContext(@NonNull ClientGuiSession screen, @Nullable String componentId,
                         @Nullable String actionId, @Nullable String value, @Nullable ActionScope scope) {
        this(screen, componentId, actionId, value, scope, screen.evaluatorGlobal(), null);
    }

    public static @NonNull ActionContext press(@NonNull ClientGuiSession screen, @NonNull String componentId,
                                               @NonNull String actionId, boolean shift) {
        val pointer = new Pointer("click".equals(actionId) ? "left" : actionId, shift);
        return new ActionContext(screen, componentId, actionId, "", null, screen.evaluatorGlobal(), pointer);
    }

    private ActionContext(@NonNull ClientGuiSession screen, @Nullable String componentId,
                          @Nullable String actionId, @Nullable String value, @Nullable ActionScope scope,
                          @NonNull Map<String, Object> global, @Nullable Pointer pointer) {
        this.pointer = pointer;
        this.screen = screen;
        this.componentId = componentId == null ? "" : componentId;
        this.actionId = actionId == null ? "" : actionId;
        this.value = value == null ? "" : value;
        this.scope = scope;
        this.client = new ActionApi(screen, scope);
        this.global = global;
    }

    public boolean cancelled() { return scope != null && scope.isCancelled(); }

    @NonNull
    public ActionContext withValue(@Nullable String nextValue) {
        val result = new ActionContext(screen, componentId, actionId, nextValue, scope, global, pointer);
        result.sync = sync;
        return result;
    }

    @NonNull
    public ActionContext withSync(boolean nextSync) {
        val result = new ActionContext(screen, componentId, actionId, value, scope, global, pointer);
        result.sync = nextSync;
        return result;
    }

    @NonNull
    public ActionContext copy() {
        return withSync(sync);
    }

    @NonNull
    public Bindings bindings() {
        val variables = new LinkedHashMap<String, Object>(screen.evaluatorVariables());
        return new ClientScriptContext(screen.guiId(), componentId, actionId, value, variables, global, client)
            .bindings(PlayerParser.currentView());
    }

    @NonNull
    public ClientGuiSession screen() { return screen; }

    @NonNull
    public String componentId() { return componentId; }

    @NonNull
    public String actionId() { return actionId; }

    @NonNull
    public String value() { return value; }

    @NonNull
    public ActionApi client() { return client; }

    @NonNull
    public Map<String, Object> global() { return global; }

}
