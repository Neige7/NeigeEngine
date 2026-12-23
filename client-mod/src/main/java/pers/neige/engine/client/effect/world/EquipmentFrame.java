package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.PoseStack;
import java.util.List;
import org.jetbrains.annotations.Nullable;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;

public record EquipmentFrame(@NonNull List<Piece> pieces, float time) {
    record Piece(@NonNull ModelView view, @NonNull java.util.Map<String, Integer> dyes, @Nullable Identifier texture) {}
    static final @NonNull ContextKey<EquipmentFrame> KEY = new ContextKey<>(Identifier.parse("neigeengine:equipment"));

    static void extract(@NonNull ItemModels items, @NonNull LivingEntity entity, @NonNull LivingEntityRenderState state) {
        if (state instanceof HumanoidRenderState humanoid) items.equipment(entity, humanoid);
    }

    static void mask(@NonNull HumanoidRenderState state, @NonNull EquipmentSlot slot) {
        switch (slot) {
            case HEAD -> {
                state.headEquipment = ItemStack.EMPTY;
                state.headItem.clear();
                // CustomHeadLayer handles skulls separately from armor and ordinary items.
                state.wornHeadType = null;
                state.wornHeadProfile = null;
            }
            case CHEST -> state.chestEquipment = ItemStack.EMPTY;
            case LEGS -> state.legsEquipment = ItemStack.EMPTY;
            case FEET -> state.feetEquipment = ItemStack.EMPTY;
            default -> {}
        }
    }

    public static void submit(@NonNull LivingEntityRenderState state, @NonNull PoseStack stack,
                              @NonNull SubmitNodeCollector collector, @NonNull Object renderer) {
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

    private void draw(@NonNull ModelPart part, @NonNull Piece piece, @NonNull LivingEntityRenderState state,
                      @NonNull PoseStack stack, @NonNull SubmitNodeCollector collector) {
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
