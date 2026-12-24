package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.PoseStack;
import java.util.Set;
import net.minecraft.resources.Identifier;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.SubmitNodeCollector;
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
final class ModelView implements SpecialModelRenderer<Float> {
    static final @NonNull Vector3fc[] EXTENTS = {new Vector3f(), new Vector3f(1)};
    final @NonNull String id;
    final @NonNull String part;
    final @NonNull EffectAsset asset;
    final @NonNull String mask;
    final int maskIndex;
    final @NonNull EquipmentFrame.Piece plain = new EquipmentFrame.Piece(this, java.util.Map.of(), null);
    private final @Nullable AnimationClip clip;
    private final @NonNull Matrix4f transform;
    private volatile int frames, vertices;
    final String locator, maskBone, palm, support;
    final String track;
    private java.util.Map<String, ModelView> variants;
    final float reach;
    private volatile float lastTime;

    ModelView(@NonNull String rule, @NonNull String name, @NonNull EffectAsset asset, @NonNull NbtCompound preset,
              @NonNull NbtCompound view) {
        this.id = rule + "/" + name;
        this.asset = asset;
        mask = view.getString("dye-mask", "");
        maskIndex = view.getInt("dye-texture", 0);
        locator = view.getString("locator", "");
        maskBone = view.getString("mask-bone", "");
        palm = view.getString("palm", "");
        support = view.getString("support", "");
        reach = (float)view.getDouble("reach", 0);
        if (palm.isEmpty() != support.isEmpty() || (!palm.isEmpty() && !(reach >= 2 && reach <= 256))) {
            throw new IllegalArgumentException("Invalid two-hand placement");
        }
        if (name.equals("actor") && locator.isBlank()) throw new IllegalArgumentException("Missing actor locator");
        val placement = ItemPlacement.parse(name, view);
        part = placement.part();
        track = view.getString("motion-track", "");
        transform = placement.transform();
        if (view.getBoolean("mirror-x", false)) transform.scale(-1, 1, 1);
        val animation = view.getString("clip", preset.getString("clip", ""));
        clip = animation.isEmpty() ? null : asset.clip(animation);
        if (!animation.isEmpty() && clip == null) throw new IllegalArgumentException("Missing view clip");
    }

    private ModelView(ModelView base, AnimationClip selected) {
        id = base.id;
        part = base.part;
        asset = base.asset;
        mask = base.mask;
        maskIndex = base.maskIndex;
        transform = base.transform;
        locator = base.locator;
        maskBone = base.maskBone;
        palm = base.palm;
        support = base.support;
        reach = base.reach;
        clip = selected;
        track = base.track;
    }

    @Nullable ModelView withClip(String name) {
        if (variants == null) variants = new java.util.HashMap<>();
        var variant = variants.get(name);
        if (variant != null) return variant;
        var selected = asset.clip(name);
        if (selected == null) return null;
        if (variants.size() >= 256) variants.clear();
        variant = new ModelView(this, selected);
        variants.put(name, variant);
        return variant;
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
        if (asset instanceof BedrockModel model && model.emissive()) {
            collector.submitCustomGeometry(stack, model.emissionType(), (pose, out) ->
                model.drawModel(new Matrix4f(pose.pose()).mul(transform), out, sample, true));
        }
    }

    @NonNull JsonObject state() {
        val state = new JsonObject();
        state.addProperty("frames", frames);
        if (!locator.isEmpty()) state.addProperty("locator", locator);
        state.addProperty("vertices", vertices);
        state.addProperty("time", lastTime);
        return state;
    }
}
