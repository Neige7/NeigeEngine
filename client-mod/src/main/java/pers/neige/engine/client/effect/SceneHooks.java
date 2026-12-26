package pers.neige.engine.client.effect;

import lombok.NonNull;
import lombok.val;
import net.neoforged.fml.ModLoadingContext;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.client.event.RenderFrameEvent;
import net.neoforged.neoforge.client.event.lifecycle.ClientStoppingEvent;
import net.neoforged.neoforge.client.renderstate.RegisterRenderStateModifiersEvent;
import pers.neige.engine.client.effect.navigation.Navigation;
import pers.neige.engine.client.effect.screen.ClientEnvironment;
import pers.neige.engine.client.effect.screen.ScreenEffects;
import pers.neige.engine.client.effect.screen.EntityGlow;
import pers.neige.engine.client.effect.world.WorldEffects;

final class SceneHooks {
    private SceneHooks() {}

    static void living(@NonNull RegisterRenderStateModifiersEvent event, @NonNull WorldEffects world) {
        event.registerEntityModifier(new com.google.common.reflect.TypeToken<net.minecraft.client.renderer.entity.LivingEntityRenderer<?, ?, ?>>() {},
            world::extractLiving);
    }

    static void register(@NonNull ClientEffects effects, @NonNull WorldEffects world, @NonNull Navigation navigation,
                         @NonNull ClientEnvironment environment, @NonNull ScreenEffects screenEffects) {
        ModLoadingContext.get().getActiveContainer().getEventBus().addListener(effects::registerLiving);
        val bus = NeoForge.EVENT_BUS;
        bus.addListener((RenderFrameEvent.Pre event) -> EntityGlow.begin());
        bus.addListener(EntityGlow::afterLevel);
        bus.addListener((RenderFrameEvent.Post event) -> EntityGlow.end());
        bus.addListener((ClientStoppingEvent event) -> EntityGlow.close());
        bus.addListener(world::extract);
        pers.neige.engine.client.effect.world.FirstPersonRenderer.register(world);
        bus.addListener(world::submit);
        // GameRenderer.render prepares custom geometry synchronously before this event.
        bus.addListener((RenderFrameEvent.Post event) -> world.afterFrame());
        bus.addListener((ClientStoppingEvent event) -> world.shutdown());
        bus.addListener(environment::fog);
        bus.addListener(environment::extract);
        bus.addListener(environment::renderSky);
        bus.addListener(environment::rendered);
        bus.addListener(navigation::extract);
        bus.addListener(navigation::submit);
        bus.addListener(navigation::hud);
        bus.addListener(screenEffects::render);
        bus.addListener(screenEffects::extract);
        bus.addListener(screenEffects::post);
    }
}
