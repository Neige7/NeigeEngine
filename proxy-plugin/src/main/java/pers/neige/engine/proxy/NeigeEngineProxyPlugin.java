package pers.neige.engine.proxy;

import com.google.inject.Inject;
import com.velocitypowered.api.event.Subscribe;
import com.velocitypowered.api.event.connection.PluginMessageEvent;
import com.velocitypowered.api.event.proxy.ProxyShutdownEvent;
import com.velocitypowered.api.proxy.ProxyServer;
import com.velocitypowered.api.proxy.messages.MinecraftChannelIdentifier;
import lombok.Getter;
import lombok.NonNull;
import org.slf4j.Logger;

/** Registers NeigeEngine channels so Velocity flushes them through its plugin-message path. */
@Getter
public final class NeigeEngineProxyPlugin {
    private static final @NonNull MinecraftChannelIdentifier MAIN_CHANNEL =
        MinecraftChannelIdentifier.create("neigeengine", "main");
    private static final @NonNull MinecraftChannelIdentifier ACTION_CHANNEL =
        MinecraftChannelIdentifier.create("neigeengine", "action");

    private final @NonNull ProxyServer proxy;
    private final @NonNull Logger logger;

    @Inject
    public NeigeEngineProxyPlugin(@NonNull ProxyServer proxy, @NonNull Logger logger) {
        this.proxy = proxy;
        this.logger = logger;
        proxy.getChannelRegistrar().register(MAIN_CHANNEL, ACTION_CHANNEL);
    }

    // Velocity forwards each message when its event future completes. Dispatching this diagnostic
    // to a worker per packet can reverse consecutive actions sent in the same game tick.
    @Subscribe(async = false)
    public void onPluginMessage(@NonNull PluginMessageEvent event) {
        if (!logger.isDebugEnabled()
            || !MAIN_CHANNEL.equals(event.getIdentifier()) && !ACTION_CHANNEL.equals(event.getIdentifier())) {
            return;
        }
        logger.debug("NeigeEngine plugin message channel={} bytes={} source={} target={} result={}",
            event.getIdentifier().getId(), event.getData().length,
            event.getSource().getClass().getSimpleName(), event.getTarget().getClass().getSimpleName(),
            event.getResult());
    }

    @Subscribe
    public void onShutdown(@NonNull ProxyShutdownEvent event) {
        proxy.getChannelRegistrar().unregister(MAIN_CHANNEL, ACTION_CHANNEL);
    }
}
