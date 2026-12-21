package pers.neige.engine.client.network;

import io.netty.buffer.Unpooled;
import lombok.NonNull;
import lombok.val;
import net.minecraft.network.FriendlyByteBuf;
import pers.neige.engine.client.platform.ResourceLocations;

/** Forge uses a channel id followed by the three fields of the engine payload. */
public final class ServerboundCustomPayloadPacket {
    private ServerboundCustomPayloadPacket() {}

    public static net.minecraft.network.protocol.game.@NonNull ServerboundCustomPayloadPacket of(@NonNull GuiActionPayload payload) {
        return new net.minecraft.network.protocol.game.ServerboundCustomPayloadPacket(
            ResourceLocations.fromNamespaceAndPath("neigeengine", "action"), encode(payload));
    }

    private static @NonNull FriendlyByteBuf encode(@NonNull GuiActionPayload payload) {
        val buffer = new FriendlyByteBuf(Unpooled.buffer());
        try {
            buffer.writeUtf(payload.kind()).writeUtf(payload.guiId()).writeByteArray(payload.data());
            if (buffer.readableBytes() > 32767) throw new IllegalArgumentException("Plugin message too large");
            return buffer;
        } catch (RuntimeException error) {
            buffer.release();
            throw error;
        }
    }
}
