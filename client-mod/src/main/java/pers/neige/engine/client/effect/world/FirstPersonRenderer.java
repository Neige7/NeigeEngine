package pers.neige.engine.client.effect.world;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.HumanoidArm;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.RenderArmEvent;
import net.neoforged.neoforge.common.NeoForge;
import org.joml.Matrix4f;
import pers.neige.engine.client.effect.Molang;

/** Only vanilla's physical arm pass. Keep maps, item models and their use transforms independent. */
public final class FirstPersonRenderer {
    private record Frame(BedrockModel model, WorldEffects.Metrics metrics, float elapsed, Molang.Query query) {}
    private static final ContextKey<Frame> ARM = new ContextKey<>(Identifier.parse("neigeengine:first_person"));

    private FirstPersonRenderer() {}

    public static void register(WorldEffects world) {
        NeoForge.EVENT_BUS.addListener((ExtractLevelRenderStateEvent event) -> {
            var state = event.getRenderState().playerRenderState;
            state.setRenderData(ARM, null);
            var mc = Minecraft.getInstance();
            var player = mc.player;
            if (player == null || player.level() != event.getLevel() || mc.getCameraEntity() != player
                || !mc.options.getCameraType().isFirstPerson() || player.isScoping()) return;
            var actor = world.firstPerson(player);
            if (actor == null) return;
            float delta = event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
            actor.snapshot(player, delta);
            state.setRenderData(ARM, new Frame((BedrockModel) actor.asset, actor.metrics,
                (actor.age + delta) / 20f, actor.query));
        });
        NeoForge.EVENT_BUS.addListener(FirstPersonRenderer::submit);
    }

    private static void submit(RenderArmEvent event) {
        var state = event.getPlayerRenderState();
        var frame = state.getRenderData(ARM);
        if (frame == null || !state.hasPlayer || state.firstPersonHandsAndItems.isScoping) return;
        boolean right = event.getArm() == HumanoidArm.RIGHT;
        var model = frame.model;
        var pose = model.armPose(right, frame.elapsed, event.getLightCoords(), OverlayTexture.NO_OVERLAY, frame.query);
        var collector = event.getSubmitNodeCollector();
        collector.submitCustomGeometry(event.getPoseStack(), model.renderType(), (matrix, out) -> {
            frame.metrics.armVertices = model.drawArm(right, new Matrix4f(matrix.pose()), out, pose, false);
            if (right) frame.metrics.rightArmFrames++;
            else frame.metrics.leftArmFrames++;
        });
        if (model.emissive()) {
            collector.submitCustomGeometry(event.getPoseStack(), model.emissionType(), (matrix, out) ->
                model.drawArm(right, new Matrix4f(matrix.pose()), out, pose, true));
        }
        event.setCanceled(true);
    }
}
