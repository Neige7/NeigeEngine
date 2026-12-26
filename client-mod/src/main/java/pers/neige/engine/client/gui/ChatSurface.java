package pers.neige.engine.client.gui;

import pers.neige.engine.client.internal.Registration;

import java.util.List;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicReference;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.ChatScreen;
import net.minecraft.client.multiplayer.chat.GuiMessage;
import org.jetbrains.annotations.Nullable;

/** A client-local chat renderer. Vanilla retains its history, restrictions, input and delivery. */
public interface ChatSurface {
    static AutoCloseable register(ChatSurface surface) {
        Objects.requireNonNull(surface);
        if (!ActiveChat.CURRENT.compareAndSet(null, surface)) throw new IllegalStateException("chat surface already registered");
        return new Registration(() -> ActiveChat.CURRENT.compareAndSet(surface, null));
    }
    static @Nullable ChatSurface current() {
        var s = ActiveChat.CURRENT.get();
        return s != null && s.active() ? s : null;
    }
    /** Implemented by ChatScreen to restrict edit callbacks to its own unrestricted input. */
    interface InputOwner { boolean neigeengine$ownsChatInput(EditBox widget); }

    static @Nullable ChatSurface forInput(EditBox widget) {
        if (!(net.minecraft.client.Minecraft.getInstance().gui.screen() instanceof InputOwner owner)
                || !owner.neigeengine$ownsChatInput(widget)) return null;
        return current();
    }
    boolean active();
    /** Only messages visible to the original chat renderer are supplied, in newest-first order. */
    boolean draw(GuiGraphicsExtractor graphics, List<GuiMessage> visible, int tick, boolean opened);
    void prepare(ChatScreen screen, EditBox widget);
    default boolean input(EditBox widget, GuiGraphicsExtractor graphics, int cursor, int anchor) { return false; }
    default int index(EditBox widget, double mouseX) { return -1; }
    default boolean replacesInput(ChatScreen screen) { return false; }
}
final class ActiveChat {
    static final AtomicReference<ChatSurface> CURRENT = new AtomicReference<>();
    private ActiveChat() {}
}
