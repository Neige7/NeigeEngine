package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraftforge.client.event.RenderArmEvent;
import net.minecraftforge.common.MinecraftForge;

/** Forge draws each physical arm immediately, with the vanilla item or map transform already applied. */
public final class FirstPersonRenderer {
    private FirstPersonRenderer() {}

    public static void register(@NonNull WorldEffects world) {
        MinecraftForge.EVENT_BUS.addListener((RenderArmEvent event) -> {
            val mc = Minecraft.getInstance();
            val player = event.getPlayer();
            if (player != mc.player || player.level() != mc.level || mc.getCameraEntity() != player
                || !mc.options.getCameraType().isFirstPerson() || player.isScoping()) return;
            val actor = world.firstPerson(player);
            if (actor == null) return;
            val model = (BedrockModel) actor.asset;
            val right = event.getArm() == HumanoidArm.RIGHT;
            val delta = mc.getFrameTime();
            actor.snapshot(player, delta);
            val sample = model.armPose(right, (actor.age + delta) / 20f, event.getPackedLight(),
                OverlayTexture.NO_OVERLAY, actor.query);
            val pose = event.getPoseStack().last().pose();
            val buffers = event.getMultiBufferSource();
            actor.metrics.armVertices = model.drawArm(right, pose, buffers.getBuffer(model.renderType()), sample, false);
            if (right) actor.metrics.rightArmFrames++;
            else actor.metrics.leftArmFrames++;
            if (model.emissive()) model.drawArm(right, pose, buffers.getBuffer(model.emissionType()), sample, true);
            event.setCanceled(true);
        });
    }
}
