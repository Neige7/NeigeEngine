package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import net.minecraft.resources.ResourceLocation;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.client.renderer.texture.OverlayTexture;
import pers.neige.engine.client.platform.ResourceLocations;
import pers.neige.engine.client.platform.WorldFrame.ContextKey;

public record EquipmentFrame(@NonNull List<Piece> pieces, float time) {
    record Piece(@NonNull ModelView view, @NonNull java.util.Map<String, Integer> dyes, @Nullable ResourceLocation texture) {}
    static final @NonNull ContextKey<EquipmentFrame> KEY = new ContextKey<>(
        ResourceLocations.fromNamespaceAndPath("neigeengine", "equipment"));

    static void extract(@NonNull ItemModels items, @NonNull LivingEntity entity, @NonNull LivingSnapshot state) {
        if (state.humanoid) items.equipment(entity, state);
    }

    static void mask(@NonNull LivingSnapshot state, @NonNull EquipmentSlot slot) {
        state.hidden |= 1 << slot.ordinal();
    }

    public static boolean masked(@NonNull LivingEntity entity, @NonNull EquipmentSlot slot) {
        val state = ((LivingSnapshot.Holder) entity).neigeengine$frame();
        return state != null && (state.hidden & (1 << slot.ordinal())) != 0;
    }

    public static void submit(@NonNull LivingSnapshot state, @NonNull PoseStack stack,
                              @NonNull MultiBufferSource collector, @NonNull Object renderer) {
        val frame = state.getRenderData(KEY);
        if (frame == null || !(renderer instanceof HumanoidModel<?> model)) return;
        for (val piece : frame.pieces) {
            val view = piece.view();
            if ("both-legs".equals(view.part)) frame.draw(model.leftLeg, piece, state, stack, collector);
            if ("both-arms".equals(view.part)) frame.draw(model.leftArm, piece, state, stack, collector);
            val part = switch (view.part) {
                case "body" -> model.body;
                case "left-arm" -> model.leftArm;
                case "right-arm", "both-arms" -> model.rightArm;
                case "left-leg" -> model.leftLeg;
                case "right-leg", "both-legs" -> model.rightLeg;
                default -> model.head;
            };
            frame.draw(part, piece, state, stack, collector);
        }
    }

    private void draw(@NonNull ModelPart part, @NonNull Piece piece, @NonNull LivingSnapshot state,
                      @NonNull PoseStack stack, @NonNull MultiBufferSource collector) {
        if (!part.visible) return;
        stack.pushPose();
        try {
            part.translateAndRotate(stack);
            stack.scale(-1, -1, 1);
            piece.view().draw(stack, collector, time, state.lightCoords, OverlayTexture.NO_OVERLAY, piece.dyes(), piece.texture());
        } finally {
            stack.popPose();
        }
    }
}
