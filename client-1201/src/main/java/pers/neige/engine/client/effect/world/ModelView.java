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
import pers.neige.engine.client.effect.screen.EntityGlow;
import pers.neige.engine.common.nbt.NbtCompound;

/** A compiled display transform. The 1.20.1 item renderer supplies a centered pose at method entry. */
final class ModelView extends ViewData {
    final @NonNull EquipmentFrame.Piece plain = new EquipmentFrame.Piece(this, java.util.Map.of(), null);
    private volatile int frames, vertices, glowFrames;
    private volatile float lastTime;

    ModelView(@NonNull String rule, @NonNull String name, @NonNull EffectAsset asset, @NonNull NbtCompound preset,
              @NonNull NbtCompound view) {
        super(rule, name, asset, preset, view);
    }

    ModelView(@NonNull ViewData base, @NonNull AnimationClip selected) {
        super(base, selected);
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
            if (glow != null) {
                val full = new ModelPose(clip, sample.time(), null, Set.of(), "", java.util.Map.of(),
                    0xF000F0, overlay, time, null, null);
                val layer = buffers.getBuffer(RenderType.entityTranslucentEmissive(glow));
                model.drawModel(matrix, id.endsWith("/gui") ? layer : EntityGlow.capture(glow, matrix, layer), full, false, dyes);
                glowFrames++;
            } else if (model.emissive()) {
                val layer = buffers.getBuffer(model.emissionType());
                if (id.endsWith("/gui")) model.drawModel(matrix, layer, sample, true, java.util.Map.of());
                else model.drawModel(matrix, layer, sample, true);
                glowFrames++;
            }
        } else vertices = asset.draw(matrix, output, time, null, new Quaternionf());
        lastTime = time;
        frames++;
    }

    @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("frames", frames);
        if (!locator.isEmpty()) state.addProperty("locator", locator);
        state.addProperty("emissive-frames", glowFrames);
        state.addProperty("vertices", vertices);
        state.addProperty("time", lastTime);
        return state;
    }
}
