package pers.neige.engine.client.network;

import java.io.IOException;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;

import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import lombok.NonNull;

public record GuiPayload(@NonNull String kind, @NonNull String guiId, @NonNull byte[] data)
    implements CustomPacketPayload {
    public static final @NonNull CustomPacketPayload.Type<GuiPayload> TYPE = new CustomPacketPayload.Type<>(
        Identifier.fromNamespaceAndPath("neigeengine", "main")
    );
    public static final @NonNull StreamCodec<RegistryFriendlyByteBuf, GuiPayload> STREAM_CODEC = StreamCodec.composite(
        ByteBufCodecs.STRING_UTF8, GuiPayload::kind,
        ByteBufCodecs.STRING_UTF8, GuiPayload::guiId,
        ByteBufCodecs.BYTE_ARRAY, GuiPayload::data,
        GuiPayload::new
    );

    public @NonNull NbtCompound tag() throws IOException {
        return NbtCodec.decode(data);
    }

    @Override
    public @NonNull CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
