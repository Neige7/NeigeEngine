package pers.neige.engine.effect.navigation;

import java.io.IOException;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import org.bukkit.plugin.messaging.Messenger;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.common.network.NavigationCommand;

/** One validated catalog per reload. The available space in effect-data varies by viewer. */
@RequiredArgsConstructor
public final class NavigationPackets {
    private final @NonNull NbtCompound styles;
    private final @NonNull AtomicBoolean warned = new AtomicBoolean();

    public @NonNull java.util.Set<String> ids() {
        return java.util.Set.copyOf(styles.values().keySet());
    }

    public boolean attach(@NonNull NbtCompound reply, @NonNull ClientLink link, int extra, @NonNull Consumer<String> warning) {
        if (styles.values().isEmpty() || !link.ready() || !link.supports(ClientCapabilities.NAVIGATION)
            || !ClientCapabilities.supportsExtra(extra, ClientCapabilities.NAVIGATION_STYLES)) return false;
        reply.putCompound("navigations", styles);
        try {
            if (GuiPacket.of("effect-data", "effects", reply).encode().length <= Messenger.MAX_MESSAGE_SIZE) return true;
        } catch (IOException | IllegalArgumentException invalid) {
            // Keep the original handshake intact if the extended envelope cannot be encoded.
        }
        reply.remove("navigations");
        if (warned.compareAndSet(false, true)) {
            warning.accept("附加 navigations/ 后 effect-data 无法编码或超过 " + Messenger.MAX_MESSAGE_SIZE
                + " 字节，受影响的会话使用默认导航。请减少下发的预设或样式数量。");
        }
        return false;
    }

    public @Nullable NbtCompound command(@NonNull String revision, @NonNull String text, @Nullable String style, boolean published) {
        val target = NavigationCommand.parse(text, 0, 0, 0);
        if (target == null || style != null && (target.stop() || !styles.contains(style))) return null;
        val data = new NbtCompound().putString("revision", revision).putString("command", text.trim());
        if (style != null && published) data.putString("style", style);
        return data;
    }
}
