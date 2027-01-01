package pers.neige.engine.client;

import lombok.NonNull;
import lombok.val;
import net.minecraft.resources.Identifier;
import net.minecraft.server.packs.resources.ResourceManagerReloadListener;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.client.event.AddClientReloadListenersEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiLayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import pers.neige.engine.client.gui.interfaceview.InterfaceManager;
import pers.neige.engine.client.gui.overlay.OverlayInstance;
import pers.neige.engine.client.gui.overlay.OverlayManager;
import pers.neige.engine.client.network.GuiActionPayload;
import pers.neige.engine.client.network.GuiPayload;
import pers.neige.engine.client.resource.ClientResourceManager;

final class ClientBootstrap {
    private ClientBootstrap() {}

    static void register(@NonNull ClientResourceManager resources, @NonNull OverlayManager overlays,
                         @NonNull InterfaceManager interfaces, java.util.function.@NonNull Consumer<ClientTickEvent.Post> tick) {
        val bus = ModLoadingContext.get().getActiveContainer().getEventBus();
        bus.addListener(ClientBootstrap::registerPayloads);
        bus.addListener(resources::registerPackFinder);
        bus.addListener((AddClientReloadListenersEvent event) -> event.addListener(
            Identifier.fromNamespaceAndPath("neigeengine", "resources"),
            (ResourceManagerReloadListener) resources::onResourcesReloaded));
        bus.addListener(overlays::registerLayer);
        bus.addListener(interfaces::registerLayer);
        NeoForge.EVENT_BUS.addListener((ClientTickEvent.Post event) -> tick.accept(event));
        NeoForge.EVENT_BUS.addListener((RenderGuiLayerEvent.Pre event) -> {
            if (OverlayInstance.isVanillaLayerHidden(event.getName())) event.setCanceled(true);
        });
    }

    private static void registerPayloads(@NonNull RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(GuiPayload.TYPE, GuiPayload.STREAM_CODEC,
            (payload, context) -> NeigeEngineMod.receive(payload, context::enqueueWork));
        event.registrar("1").optional().playToServer(GuiActionPayload.TYPE, GuiActionPayload.STREAM_CODEC,
            (payload, context) -> {});
        NeigeEngineMod.registered();
    }

    static void disconnect() {
        OverlayInstance.clearHiddenLayers();
        pers.neige.engine.client.gui.sound.ClientUiSound.clear();
    }
}
