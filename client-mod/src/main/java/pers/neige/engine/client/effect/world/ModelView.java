package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.item.ItemStackRenderState;
import net.minecraft.client.renderer.special.SpecialModelRenderer;
import net.minecraft.world.item.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import org.joml.Vector3f;
import org.joml.Vector3fc;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.common.nbt.NbtCompound;

/** A compiled display transform. Render submissions capture time and never reference the live stack. */
final class ModelView extends ViewData implements SpecialModelRenderer<Float> {
    static final @NonNull Vector3fc[] EXTENTS = {new Vector3f(), new Vector3f(1)};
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

    void install(@NonNull ItemStackRenderState state, float time) {
        val layer = state.newLayer();
        layer.setExtents(() -> ModelView.EXTENTS);
        layer.setUsesBlockLight(false);
        layer.setupSpecialModel(this, time);
        state.appendModelIdentityElement(this);
        if (animated()) state.setAnimated();
    }

    boolean animated() {
        return clip != null || asset instanceof WorldSprite sprite && sprite.animated()
            || asset instanceof BedrockModel model && model.animated();
    }

    @Override
    public void getExtents(@NonNull Consumer<Vector3fc> output) {
        for (val point : EXTENTS) output.accept(point);
    }

    @Override
    public @NonNull Float extractArgument(@NonNull ItemStack stack) { return 0f; }

    @Override
    public void submit(@NonNull Float time, @NonNull PoseStack stack, @NonNull SubmitNodeCollector collector,
                       int light, int overlay, boolean foil, int outline) {
        stack.pushPose();
        try {
            stack.translate(0.5f, 0.5f, 0.5f);
            draw(stack, collector, time, light, overlay);
        } finally {
            stack.popPose();
        }
    }

    void draw(@NonNull PoseStack stack, @NonNull SubmitNodeCollector collector, float time, int light, int overlay) {
        draw(stack, collector, time, light, overlay, java.util.Map.of(), null);
    }

    void draw(@NonNull PoseStack stack, @NonNull SubmitNodeCollector collector, float time, int light, int overlay,
              @NonNull java.util.Map<String, Integer> dyes, @Nullable Identifier texture) {
        val type = texture != null ? RenderTypes.entityCutout(texture, false)
            : asset instanceof WorldSprite sprite ? sprite.renderType(sprite.frame(time)) : asset.renderType();
        val sample = asset instanceof BedrockModel ? new ModelPose(clip, clip == null ? time : clip.time(time), null,
            Set.of(), "", java.util.Map.of(), light, overlay, time, null, null) : null;
        collector.submitCustomGeometry(stack, type, (pose, output) -> {
            val matrix = new Matrix4f(pose.pose()).mul(transform);
            if (asset instanceof BedrockModel model) {
                vertices = model.drawModel(matrix, output, sample, false, dyes);
            } else vertices = asset.draw(matrix, output, time, null, new Quaternionf());
            lastTime = time;
            frames++;
        });
        if (asset instanceof BedrockModel model && (glow != null || model.emissive())) {
            val render = glow == null ? model.emissionType() : RenderTypes.entityTranslucentEmissive(glow);
            collector.submitCustomGeometry(stack, render, (pose, out) -> {
                val matrix = new Matrix4f(pose.pose()).mul(transform);
                boolean gui = id.endsWith("/gui");
                if (glow != null) {
                    val sink = gui ? out : pers.neige.engine.client.effect.screen.EntityGlow.capture(glow, matrix, out);
                    val full = new ModelPose(clip, sample.time(), null, Set.of(), "", java.util.Map.of(),
                        0xF000F0, overlay, time, null, null);
                    model.drawModel(matrix, sink, full, false, dyes);
                } else if (gui) model.drawModel(matrix, out, sample, true, java.util.Map.of());
                else model.drawModel(matrix, out, sample, true);
                glowFrames++;
            });
        }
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
