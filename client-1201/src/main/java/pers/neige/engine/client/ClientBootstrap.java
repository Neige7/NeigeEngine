package pers.neige.engine.client;

import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.minecraftforge.client.event.RegisterClientReloadListenersEvent;
import net.minecraftforge.client.event.RenderGuiOverlayEvent;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import net.minecraftforge.network.NetworkEvent;
import net.minecraftforge.network.NetworkRegistry;
import pers.neige.engine.client.gui.interfaceview.InterfaceManager;
import pers.neige.engine.client.gui.overlay.OverlayInstance;
import pers.neige.engine.client.gui.overlay.OverlayManager;
import pers.neige.engine.client.platform.ResourceLocations;
import pers.neige.engine.client.resource.ClientResourceManager;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.legacy.PluginFrames;

final class ClientBootstrap {
    private static final @NonNull PluginFrames FRAMES = new PluginFrames();

    private ClientBootstrap() {}

    static void register(@NonNull ClientResourceManager resources, @NonNull OverlayManager overlays,
                         @NonNull InterfaceManager interfaces, java.util.function.@NonNull Consumer<TickEvent.ClientTickEvent> tick) {
        val bus = FMLJavaModLoadingContext.get().getModEventBus();
        bus.addListener(resources::registerPackFinder);
        bus.addListener((RegisterClientReloadListenersEvent event) -> event.registerReloadListener(
            (ResourceManagerReloadListener) resources::onResourcesReloaded));
        bus.addListener(overlays::registerLayer);
        bus.addListener(interfaces::registerLayer);
        val channel = NetworkRegistry.ChannelBuilder.named(ResourceLocations.fromNamespaceAndPath("neigeengine", "main"))
            .networkProtocolVersion(() -> "1").clientAcceptedVersions(v -> true).serverAcceptedVersions(v -> true)
            .eventNetworkChannel();
        channel.addListener(ClientBootstrap::receive);
        NeigeEngineMod.registered();
        MinecraftForge.EVENT_BUS.addListener((TickEvent.ClientTickEvent event) -> {
            if (event.phase == TickEvent.Phase.END) tick.accept(event);
        });
        MinecraftForge.EVENT_BUS.addListener((RenderGuiOverlayEvent.Pre event) -> {
            if (OverlayInstance.isVanillaLayerHidden(event.getOverlay().id())) {
                event.setCanceled(true);
            }
        });
    }

    private static void receive(@NonNull NetworkEvent.ServerCustomPayloadEvent event) {
        val context = event.getSource().get();
        context.setPacketHandled(true);
        val data = event.getPayload();
        if (data == null || !data.isReadable() || data.readableBytes() > PluginFrames.LIMIT) return;
        val bytes = new byte[data.readableBytes()];
        data.readBytes(bytes);
        val connection = context.getNetworkManager();
        context.enqueueWork(() -> {
            val mc = Minecraft.getInstance();
            if (mc.getConnection() == null || mc.getConnection().getConnection() != connection) return;
            try {
                byte[] message = bytes;
                if (bytes[0] == 0) {
                    message = FRAMES.accept(bytes);
                    if (message == null) return;
                } else FRAMES.reset();
                val packet = GuiPacket.decode(message);
                NeigeEngineMod.receive(packet, Runnable::run);
            } catch (IOException | RuntimeException invalid) {
                com.mojang.logging.LogUtils.getLogger().warn("NeigeEngine rejected payload ({})", invalid.getClass().getSimpleName());
            }
        });
    }

    static void disconnect() {
        FRAMES.reset();
        OverlayInstance.clearHiddenLayers();
        pers.neige.engine.client.gui.sound.ClientUiSound.clear();
    }
}
