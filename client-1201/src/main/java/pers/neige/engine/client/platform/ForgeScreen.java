package pers.neige.engine.client.platform;

import lombok.NonNull;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.components.MultiLineEditBox;
import net.minecraft.client.gui.components.events.GuiEventListener;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.mixin.MultilineAccess;
import net.minecraft.network.chat.Component;

/** Retain vanilla dispatch to focused input widgets when a shared screen declines an event. */
public abstract class ForgeScreen extends Screen {
    private char high;
    private @Nullable GuiEventListener pendingInput;

    // GLFW sends supplementary characters as two consecutive UTF-16 units on 1.20.
    // Apply selection and the length limit once, never commit a lone half of a pair.
    @Override public final boolean charTyped(char value, int modifiers) {
        return charTyped(new CharacterEvent(value, modifiers));
    }

    public boolean charTyped(@NonNull CharacterEvent event) {
        char value = (char) event.codepoint();
        int modifiers = event.modifiers();
        var input = getFocused();
        var pending = pendingInput;
        pendingInput = null;
        if (!(input instanceof EditBox || input instanceof MultiLineEditBox)) return super.charTyped(value, modifiers);
        if (Character.isHighSurrogate(value)) {
            high = value;
            pendingInput = input;
            return true;
        }
        if (!Character.isLowSurrogate(value)) return super.charTyped(value, modifiers);
        if (input != pending) return false;
        var text = new String(new char[] {high, value});
        if (input instanceof EditBox box) box.insertText(text);
        else ((MultilineAccess) input).neigeengine$field().insertText(text);
        return true;
    }

    protected ForgeScreen(@NonNull Component title) { super(title); }

    @Override public final void render(@NonNull GuiGraphics graphics, int x, int y, float partial) {
        var frame = new GuiGraphicsExtractor(graphics);
        // Forge 1.20.1 has no separate vanilla pass for the screen background.
        if (this instanceof pers.neige.engine.client.gui.GuiScreen) extractBackground(frame, x, y, partial);
        extractRenderState(frame, x, y, partial);
    }

    public void extractRenderState(@NonNull GuiGraphicsExtractor graphics, int x, int y, float partial) {
        super.render(graphics.getGraphics(), x, y, partial);
    }

    public void extractBackground(@NonNull GuiGraphicsExtractor graphics, int x, int y, float partial) {
        renderBackground(graphics.getGraphics());
    }

    public final void init(int width, int height) { super.init(Minecraft.getInstance(), width, height); }
    @Override public final void resize(@NonNull Minecraft client, int width, int height) { resize(width, height); }
    public void resize(int width, int height) { super.resize(Minecraft.getInstance(), width, height); }

    @Override public final boolean keyPressed(int key, int scan, int modifiers) {
        return keyPressed(new KeyEvent(key, scan, modifiers));
    }
    public boolean keyPressed(@NonNull KeyEvent event) {
        return super.keyPressed(event.key(), event.scancode(), event.modifiers());
    }

    @Override public final boolean keyReleased(int key, int scan, int modifiers) {
        return keyReleased(new KeyEvent(key, scan, modifiers));
    }
    public boolean keyReleased(@NonNull KeyEvent event) {
        return super.keyReleased(event.key(), event.scancode(), event.modifiers());
    }

    @Override public final boolean mouseClicked(double x, double y, int button) {
        return mouseClicked(new MouseButtonEvent(x, y, button), false);
    }
    public boolean mouseClicked(@NonNull MouseButtonEvent event, boolean twice) {
        return super.mouseClicked(event.x(), event.y(), event.button());
    }

    @Override public final boolean mouseReleased(double x, double y, int button) {
        return mouseReleased(new MouseButtonEvent(x, y, button));
    }
    public boolean mouseReleased(@NonNull MouseButtonEvent event) {
        return super.mouseReleased(event.x(), event.y(), event.button());
    }

    @Override public final boolean mouseDragged(double x, double y, int button, double dx, double dy) {
        return mouseDragged(new MouseButtonEvent(x, y, button), dx, dy);
    }
    public boolean mouseDragged(@NonNull MouseButtonEvent event, double dx, double dy) {
        return super.mouseDragged(event.x(), event.y(), event.button(), dx, dy);
    }

    @Override public final boolean mouseScrolled(double x, double y, double dy) {
        return mouseScrolled(x, y, 0, dy);
    }
    public boolean mouseScrolled(double x, double y, double dx, double dy) {
        return super.mouseScrolled(x, y, dy);
    }
}
