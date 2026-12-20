package pers.neige.engine.client.network;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import lombok.NonNull;

public record GuiActionPayload(@NonNull String kind, @NonNull String guiId, @NonNull byte[] data)
    implements CustomPacketPayload {
    public static final @NonNull CustomPacketPayload.Type<GuiActionPayload> TYPE = new CustomPacketPayload.Type<>(
        Identifier.fromNamespaceAndPath("neigeengine", "action")
    );
    public static final @NonNull StreamCodec<RegistryFriendlyByteBuf, GuiActionPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, GuiActionPayload::kind,
        ByteBufCodecs.STRING_UTF8, GuiActionPayload::guiId,
        ByteBufCodecs.BYTE_ARRAY, GuiActionPayload::data,
        GuiActionPayload::new
    );

    @Override
    public @NonNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
