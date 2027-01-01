package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonObject;
import java.util.function.Consumer;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.AbstractWidget;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.network.chat.Component;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import pers.neige.engine.client.node.NodeResolver;
import pers.neige.engine.client.platform.ClientAccess;
import pers.neige.engine.common.gui.GuiInputData;

/** Each screen owns its own component instances. Keep the native selection and IME on the widget. */
public final class InputComponent extends GuiComponent {
    private final @NonNull GuiInputData options;
    private final @NonNull InputSubmission submission;
    private boolean drawn;
    @Getter private @Nullable AbstractWidget widget;
    @Getter private @NonNull String value = "";
    @Getter private int fontRevision;
    private @NonNull String source = "";

    public InputComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime, @NonNull ActionManager actions) {
        super(object, runtime, actions);
        options = GuiInputData.readOptions(type(), key -> jsonValue(object, key, null));
        submission = new InputSubmission(options, actions);
    }

    public @NonNull AbstractWidget layout(@NonNull GuiComponentContext context, @NonNull Font fallback,
                                           @NonNull GuiBounds bounds, @NonNull Consumer<String> changed) {
        val selected = getWidgetFont();
        val font = selected == null ? fallback : selected.resolve(context, this);
        val revision = selected == null ? 0 : selected.getRevision();
        val width = Math.max(1, bounds.width());
        val height = Math.max(1, bounds.height());
        if (widget == null) {
            source = text(context);
            value = options.normalize(source);
        }
        val reflow = widget == null || width != widget.getWidth() || revision != fontRevision;
        if (options.multiline() && reflow) {
            // MultilineTextField fixes its wrap width at construction.
            val box = ClientAccess.multiline(font, width, height, Component.literal(id()), options);
            // The text widget counts the selected text against the insertion budget before replacing it.
            // Leave room for a full replacement, then enforce the limit on the resulting value.
            box.setCharacterLimit(2 * options.maxLength());
            box.setValue(value);
            if (widget instanceof MultiLineEditBox old) box.setScrollAmount(old.scrollAmount());
            box.setValueListener(ignored -> edit(box.getValue(), changed));
            widget = box;
        } else if (widget == null) {
            val box = new ClientAccess.Editor(font, width, height, Component.literal(id()));
            if (!options.bordered()) box.borderless();
            if (options.textColor() != null) {
                box.setTextColor(options.textColor());
                box.setTextColorUneditable(options.textColor());
            }
            box.setMaxLength(options.maxLength());
            box.setValue(value);
            box.setResponder(ignored -> edit(box.getValue(), changed));
            widget = box;
        }
        widget.setPosition(bounds.x(), bounds.y());
        if (reflow) widget.setWidth(width);
        if (widget.getHeight() != height) {
            widget.setHeight(height);
            if (widget instanceof MultiLineEditBox box) box.refreshScrollAmount();
        }
        if (reflow && widget instanceof EditBox box) box.setCursorPosition(box.getCursorPosition());
        fontRevision = revision;
        return widget;
    }

    private void edit(@NonNull String edited, @NonNull Consumer<String> changed) {
        if (value.equals(edited)) return;
        if (edited.length() > options.maxLength() && widget instanceof MultiLineEditBox box) {
            box.setValue(value);
            return;
        }
        value = edited;
        changed.accept(value);
    }

    /** Programmatic writes never dispatch another change, including writes from a change handler. */
    public void setValue(@NonNull String text) {
        val next = options.normalize(text);
        if (next.equals(value)) return;
        value = next;
        if (widget instanceof EditBox box) box.setValue(value);
        else if (widget instanceof MultiLineEditBox box) box.setValue(value);
    }

    public void refreshSource(@NonNull GuiComponentContext context) {
        // Do not act on a new server state until the player has seen its frame.
        drawn = false;
        val next = text(context);
        if (source.equals(next)) return;
        source = next;
        setValue(next);
    }

    public int length() { return value.length(); }
    public int remaining() { return options.maxLength() - length(); }

    public boolean focused() { return widget != null && widget.isFocused(); }

    public boolean enter(@NonNull GuiComponentContext context, boolean soleUnfocused, boolean first) {
        if (!(widget instanceof ClientAccess.Editor box) || !submission.accepts(focused(), soleUnfocused,
            drawn && box.active && box.visible && box.editable(), box.composing())) return false;
        if (first) submission.submit(context, id(), value);
        return true;
    }

    @Override
    public boolean isInteractive() {
        return true;
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        if (widget == null || !widget.visible) return;
        widget.extractRenderState(graphics, mouseX, mouseY, 0);
        drawn = true;
        if (!value.isEmpty() || options.placeholder().isEmpty() || options.multiline() && focused()
            || widget instanceof ClientAccess.Editor box && box.composing()) return;
        val hint = NodeResolver.parse(options.placeholder(), context.evaluationContext(this));
        if (hint == null || hint.isEmpty()) return;
        val font = getWidgetFont() == null ? context.fontRenderer() : getWidgetFont().resolve(context, this);
        graphics.enableScissor(bounds.x(), bounds.y(), bounds.x() + bounds.width(), bounds.y() + bounds.height());
        try {
            // Match the native edit origin, including the text area's padding without a background.
            int x = options.multiline() || options.bordered() ? 4 : 0;
            int y = options.multiline() ? 4 : options.bordered() ? (bounds.height() - 8) / 2 : 0;
            graphics.text(font, hint, bounds.x() + x + options.offsetX(), bounds.y() + y + options.offsetY(),
                context.applyAlpha(this, options.placeholderColor()));
        } finally {
            graphics.disableScissor();
        }
    }
}
