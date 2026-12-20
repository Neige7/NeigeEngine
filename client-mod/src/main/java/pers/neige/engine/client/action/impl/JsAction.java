package pers.neige.engine.client.action.impl;

import pers.neige.engine.client.action.*;

import javax.script.CompiledScript;
import lombok.Getter;
import lombok.NonNull;

@Getter
public final class JsAction extends Action {
    private final @NonNull String source;
    private final @NonNull CompiledScript script;

    public JsAction(@NonNull ActionManager manager, @NonNull String source) {
        super(manager); this.source = source;
        try { script = manager.runtime().compile(source); }
        catch (Exception error) { throw new IllegalArgumentException("Invalid client JS action", error); }
    }

    @Override public @NonNull ActionType getType() { return ActionType.JS; }

    @Override protected @NonNull java.util.concurrent.CompletableFuture<ActionResult> evalAction(
        @NonNull ActionContext context) throws Exception {
        return manager.actionResult(script.eval(context.bindings()));
    }

    /** Nashorn bindings expose the client session and must be entered on the client thread. */
    @Override public boolean canRunInOtherThread() { return false; }

    @NonNull String source() { return source; }
}
