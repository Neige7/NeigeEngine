package pers.neige.engine.client.gui.component.impl;

import java.util.List;
import javax.script.CompiledScript;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.Action;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionType;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.common.gui.GuiInputData;

/** Compiles configuration once. Drafts only enter the normal action context as data. */
final class InputSubmission {
    private final @NonNull GuiInputData options;
    private final @NonNull ActionManager manager;
    private final @NonNull List<Action> actions;
    private final @Nullable CompiledScript condition;

    InputSubmission(@NonNull GuiInputData options, @NonNull ActionManager manager) {
        this.options = options;
        this.manager = manager;
        val spec = options.submitOnEnter();
        actions = spec == null ? List.of() : manager.compileObjects(spec.actions());
        condition = spec == null ? null : manager.compileCondition(spec.condition());
    }

    boolean accepts(boolean focused, boolean soleUnfocused, boolean active, boolean composing) {
        val spec = options.submitOnEnter();
        return spec != null && !options.multiline() && active && !composing
            && (focused || soleUnfocused && spec.unfocused());
    }

    void submit(@NonNull ClientGuiSession screen, @NonNull String id, @NonNull String draft) {
        val spec = options.submitOnEnter();
        if (spec == null || options.multiline() || spec.condition() != null && condition == null
            || actions.stream().anyMatch(action -> action.getType() == ActionType.NULL)) return;
        val value = options.trimNonblank() ? draft.strip() : draft;
        if (options.trimNonblank() && value.isEmpty()) return;
        val context = new ActionContext(screen, id, "submit-on-enter", value);
        if (!manager.condition(condition, context)) return;
        // The first action (including a post's input map) sees the normalized draft through both node APIs.
        if (!value.equals(draft) && !screen.setInput(id, value)) return;
        val result = manager.execute(actions, context);
        // Clear at dispatch, never on a late response that could overwrite the next draft.
        val dispatched = result.handle((r, error) -> error == null && !r.isStop()).getNow(true);
        if (!value.equals(screen.guiValue("input", id))) return; // A handler replaced this field.
        if (!dispatched && !value.equals(draft)) screen.setInput(id, draft);
        else if (dispatched && options.clearOnSubmit()) screen.setInput(id, "");
    }
}
