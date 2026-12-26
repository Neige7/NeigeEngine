package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.phys.Vec3;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

/** Immutable draw inputs extracted from a living entity. No lookup of live entities on the render thread. */
public record LivingFrame(@NonNull BedrockModel model, @NonNull ModelPose pose, @NonNull Vec3 offset,
                          @Nullable Hand main, @Nullable Hand off, @NonNull WorldEffects.Metrics metrics) {
    static final @NonNull ContextKey<LivingFrame> MODEL = new ContextKey<>(Identifier.parse("neigeengine:living_model"));
    static final @NonNull ContextKey<Quaternionf> SEAT = new ContextKey<>(Identifier.parse("neigeengine:seat"));

    record Hand(@Nullable ItemStackRenderState item, @NonNull Matrix4f transform, @Nullable ModelView fitted, float time) {}

    static @NonNull Hand fitted(@NonNull LivingEntity entity, @NonNull Matrix4f transform, @NonNull ModelView view, float time) {
        return new Hand(null, transform, view, time);
    }

    static @Nullable Hand hand(@NonNull LivingEntity entity, @NonNull ItemStack stack, @NonNull ItemDisplayContext view,
                               @NonNull Matrix4f transform) {
        val item = new ItemStackRenderState();
        Minecraft.getInstance().getItemModelResolver().updateForLiving(item, stack, view, entity);
        return item.isEmpty() ? null : new Hand(item, transform, null, 0);
    }

    static int overlay(@NonNull LivingEntity entity, @NonNull LivingEntityRenderState state) {
        return LivingEntityRenderer.getOverlayCoords(state, 0);
    }

    public static void tilt(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack) {
        val tilt = state.getRenderData(SEAT);
        if (tilt != null) stack.rotate(tilt);
    }

    public static boolean replace(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack,
                                  @NonNull SubmitNodeCollector collector) {
        val frame = state.getRenderData(MODEL);
        if (frame == null) return false;
        stack.pushPose();
        try {
            tilt(state, stack);
            stack.rotate(com.mojang.math.Axis.YP.rotationDegrees(180 - state.bodyRot));
            stack.translate(frame.offset);
            val metrics = frame.metrics;
            collector.submitCustomGeometry(stack, frame.model.renderType(), (matrix, out) -> {
                metrics.vertices = frame.model.drawWorld(new Matrix4f(matrix.pose()), out, frame.pose, false);
                metrics.layers = frame.pose.layers();
                metrics.frames++;
                metrics.time = frame.pose.time();
                if (frame.pose.blend() != null) metrics.blendedFrames++;
            });
            if (frame.model.emissive()) {
                collector.submitCustomGeometry(stack, frame.model.emissionType(), (matrix, out) ->
                    metrics.emissiveVertices = frame.model.drawWorld(new Matrix4f(matrix.pose()), out, frame.pose, true));
            }
            metrics.handItems = frame.submitHand(frame.main, stack, collector, state.outlineColor)
                + frame.submitHand(frame.off, stack, collector, state.outlineColor);
            metrics.nameVisible = state.nameTag != null;
            metrics.submitted++;
            return true;
        } finally {
            stack.popPose();
        }
    }

    private int submitHand(@Nullable Hand hand, @NonNull PoseStack stack, @NonNull SubmitNodeCollector collector, int outline) {
        if (hand == null) return 0;
        stack.pushPose();
        try {
            stack.mulPose(hand.transform);
            if (hand.fitted != null) hand.fitted.draw(stack, collector, hand.time, pose.light(), pose.overlay());
            else if (hand.item != null) hand.item.submit(stack, collector, pose.light(), pose.overlay(), outline);
        } finally {
            stack.popPose();
        }
        return 1;
    }
}
