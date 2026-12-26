package pers.neige.engine.client.effect;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import net.minecraftforge.event.TickEvent;
import pers.neige.engine.client.platform.WorldFrame;
import pers.neige.engine.client.effect.navigation.Navigation;
import pers.neige.engine.client.effect.screen.ClientEnvironment;
import pers.neige.engine.client.effect.screen.EntityGlow;
import pers.neige.engine.client.effect.screen.ScreenEffects;
import pers.neige.engine.client.effect.world.WorldEffects;

final class SceneHooks {
    private SceneHooks() {}

    static void living(@NonNull net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent event, @NonNull WorldEffects world) {
        WorldFrame.bind(world);
    }

    static void register(@NonNull ClientEffects effects, @NonNull WorldEffects world, @NonNull Navigation navigation,
                         @NonNull ClientEnvironment environment, @NonNull ScreenEffects screenEffects) {
        val bus = MinecraftForge.EVENT_BUS;
        pers.neige.engine.client.effect.world.FirstPersonRenderer.register(world);
        net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext.get().getModEventBus().addListener(effects::registerLiving);
        bus.addListener((net.minecraftforge.event.level.LevelEvent.Unload event) -> {
            if (event.getLevel() == Minecraft.getInstance().level) pers.neige.engine.client.platform.WorldProjection.clear();
        });
        bus.addListener((RenderLevelStageEvent event) -> {
            if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) EntityGlow.afterLevel(event);
            if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_PARTICLES) return;
            val level = Minecraft.getInstance().level;
            if (level == null) return;
            pers.neige.engine.client.platform.WorldProjection.capture(event);
            val frame = new WorldFrame(event, level);
            world.extract(frame);
            navigation.extract(frame);
            try {
                world.submit(frame);
                navigation.submit(frame);
            } finally {
                frame.finish();
            }
        });
        bus.addListener((TickEvent.RenderTickEvent event) -> {
            if (event.phase == TickEvent.Phase.START) EntityGlow.begin();
            else {
                EntityGlow.end();
                world.afterFrame();
            }
        });
        environment.register();
        bus.addListener(navigation::hud);
        screenEffects.register();
    }
}
