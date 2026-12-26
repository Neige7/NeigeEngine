package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.PoseStack;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ItemDisplayContext;
import pers.neige.engine.client.platform.ResourceLocations;
import pers.neige.engine.client.platform.WorldFrame.ContextKey;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;

public record LivingFrame(@NonNull BedrockModel model, @NonNull ModelPose pose, @NonNull Vec3 offset,
                          @Nullable Hand main, @Nullable Hand off, @NonNull WorldEffects.Metrics metrics) {
    static final @NonNull ContextKey<LivingFrame> MODEL = new ContextKey<>(
        ResourceLocations.fromNamespaceAndPath("neigeengine", "living_model"));
    static final @NonNull ContextKey<Quaternionf> SEAT = new ContextKey<>(
        ResourceLocations.fromNamespaceAndPath("neigeengine", "seat"));

    record Hand(@NonNull LivingEntity owner, @NonNull ItemStack stack, @NonNull ItemDisplayContext display,
                @NonNull Matrix4f transform, @Nullable ModelView fitted, float time) {}

    static @NonNull Hand fitted(@NonNull LivingEntity entity, @NonNull Matrix4f transform, @NonNull ModelView view, float time) {
        return new Hand(entity, ItemStack.EMPTY, ItemDisplayContext.NONE, transform, view, time);
    }

    static @NonNull Hand hand(@NonNull LivingEntity entity, @NonNull ItemStack stack, @NonNull ItemDisplayContext view,
                             @NonNull Matrix4f transform) {
        return new Hand(entity, stack, view, transform, null, 0);
    }

    static int overlay(@NonNull LivingEntity entity, @NonNull LivingSnapshot state) {
        return LivingEntityRenderer.getOverlayCoords(entity, 0);
    }

    public static void tilt(@NonNull LivingSnapshot state, @NonNull PoseStack stack) {
        val offset = state.passengerOffset;
        if (offset != null) stack.translate(offset.x, offset.y, offset.z);
        val tilt = state.getRenderData(SEAT);
        if (tilt != null) stack.mulPose(tilt);
    }

    public static boolean replace(@NonNull LivingSnapshot state, @NonNull PoseStack stack,
                                  @NonNull MultiBufferSource collector) {
        val frame = state.getRenderData(MODEL);
        if (frame == null) return false;
        stack.pushPose();
        try {
            tilt(state, stack);
            stack.mulPose(com.mojang.math.Axis.YP.rotationDegrees(180 - state.bodyRot));
            stack.translate(frame.offset.x, frame.offset.y, frame.offset.z);
            val metrics = frame.metrics;
            val out = collector.getBuffer(frame.model.renderType());
            metrics.vertices = frame.model.drawWorld(new Matrix4f(stack.last().pose()), out, frame.pose, false);
            if (frame.model.emissive()) {
                metrics.emissiveVertices = frame.model.drawWorld(new Matrix4f(stack.last().pose()),
                    collector.getBuffer(frame.model.emissionType()), frame.pose, true);
            }
            metrics.layers = frame.pose.layers();
            metrics.frames++;
            metrics.time = frame.pose.time();
            if (frame.pose.blend() != null) metrics.blendedFrames++;
            metrics.handItems = frame.submitHand(frame.main, stack, collector)
                + frame.submitHand(frame.off, stack, collector);
            metrics.nameVisible = state.nameTag != null;
            metrics.submitted++;
            return true;
        } finally {
            stack.popPose();
        }
    }

    private int submitHand(@Nullable Hand hand, @NonNull PoseStack stack, @NonNull MultiBufferSource collector) {
        if (hand == null) return 0;
        stack.pushPose();
        try {
            stack.mulPoseMatrix(hand.transform);
            if (hand.fitted != null) hand.fitted.draw(stack, collector, hand.time, pose.light(), pose.overlay());
            else Minecraft.getInstance().getItemRenderer().renderStatic(hand.owner, hand.stack, hand.display,
                hand.display == ItemDisplayContext.THIRD_PERSON_LEFT_HAND, stack, collector,
                hand.owner.level(), pose.light(), pose.overlay(), hand.owner.getId());
        } finally {
            stack.popPose();
        }
        return 1;
    }
}
