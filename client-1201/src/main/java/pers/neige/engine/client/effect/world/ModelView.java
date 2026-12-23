package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.client.renderer.RenderType;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.MultiBufferSource;
import pers.neige.engine.client.platform.ItemRenderContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.common.nbt.NbtCompound;

/** A compiled display transform. The 1.20.1 item renderer supplies a centered pose at method entry. */
final class ModelView {
    final @NonNull String id;
    final @NonNull String part;
    final @NonNull EffectAsset asset;
    final @NonNull String mask;
    final int maskIndex;
    final @NonNull EquipmentFrame.Piece plain = new EquipmentFrame.Piece(this, java.util.Map.of(), null);
    private final @Nullable AnimationClip clip;
    private final @NonNull Matrix4f transform;
    private volatile int frames, vertices;
    private volatile float lastTime;

    ModelView(@NonNull String rule, @NonNull String name, @NonNull EffectAsset asset, @NonNull NbtCompound preset,
              @NonNull NbtCompound view) {
        this.id = rule + "/" + name;
        this.asset = asset;
        mask = view.getString("dye-mask", "");
        maskIndex = view.getInt("dye-texture", 0);
        val placement = ItemPlacement.parse(name, view);
        part = placement.part();
        transform = placement.transform();
        val animation = view.getString("clip", preset.getString("clip", ""));
        clip = animation.isEmpty() ? null : asset.clip(animation);
        if (!animation.isEmpty() && clip == null) throw new IllegalArgumentException("Missing view clip");
    }

    void install(@NonNull ItemRenderContext state, float time) {
        draw(state.stack(), state.buffers(), time, state.light(), state.overlay());
    }

    void draw(@NonNull PoseStack stack, @NonNull MultiBufferSource buffers, float time, int light, int overlay) {
        draw(stack, buffers, time, light, overlay, java.util.Map.of(), null);
    }

    void draw(@NonNull PoseStack stack, @NonNull MultiBufferSource buffers, float time, int light, int overlay,
              @NonNull java.util.Map<String, Integer> dyes, @Nullable ResourceLocation texture) {
        val type = texture != null ? RenderType.entityCutoutNoCull(texture, false)
            : asset instanceof WorldSprite sprite ? sprite.renderType(sprite.frame(time)) : asset.renderType();
        val output = buffers.getBuffer(type);
        val matrix = new Matrix4f(stack.last().pose()).mul(transform);
        if (asset instanceof BedrockModel model) {
            val sample = new ModelPose(clip, clip == null ? time : clip.time(time), null, Set.of(), "",
                java.util.Map.of(), light, overlay, time, null, null);
            vertices = model.drawModel(matrix, output, sample, false, dyes);
            if (model.emissive()) model.drawModel(matrix, buffers.getBuffer(model.emissionType()), sample, true);
        } else vertices = asset.draw(matrix, output, time, null, new Quaternionf());
        lastTime = time;
        frames++;
    }

    @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("frames", frames);
        state.addProperty("vertices", vertices);
        state.addProperty("time", lastTime);
        return state;
    }
}
