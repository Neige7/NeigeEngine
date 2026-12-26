package pers.neige.engine.client.effect.world;

import lombok.NonNull;
import lombok.val;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.common.nbt.NbtCompound;

/** Both renderers must preserve the same placement, dyes and emissive mask when switching clips. */
abstract class ViewData {
    final @NonNull String id;
    final @NonNull String part;
    final @NonNull EffectAsset asset;
    final @NonNull String mask;
    final int maskIndex;
    final @Nullable AnimationClip clip;
    final @NonNull Matrix4f transform;
    final @NonNull String locator, maskBone, palm, support;
    final @NonNull String track;
    private @Nullable java.util.Map<String, ModelView> variants;
    final float reach;
    final @Nullable Identifier glow;

    ViewData(@NonNull String rule, @NonNull String name, @NonNull EffectAsset asset, @NonNull NbtCompound preset,
              @NonNull NbtCompound view) {
        this.id = rule + "/" + name;
        this.asset = asset;
        mask = view.getString("dye-mask", "");
        maskIndex = view.getInt("dye-texture", 0);
        locator = view.getString("locator", "");
        maskBone = view.getString("mask-bone", "");
        palm = view.getString("palm", "");
        support = view.getString("support", "");
        reach = (float) view.getDouble("reach", 0);
        if (palm.isEmpty() != support.isEmpty() || (!palm.isEmpty() && !(reach >= 2 && reach <= 256))) {
            throw new IllegalArgumentException("Invalid two-hand placement");
        }
        if (name.equals("actor") && locator.isBlank()) throw new IllegalArgumentException("Missing actor locator");
        val value = view.getString("emissive", "");
        glow = value.isEmpty() ? null : Identifier.parse(value);
        if (glow != null && (!(asset instanceof BedrockModel)
                || net.minecraft.client.Minecraft.getInstance().getResourceManager().getResource(glow).isEmpty())) {
            throw new IllegalArgumentException("Missing emissive layer");
        }
        val placement = ItemPlacement.parse(name, view);
        part = placement.part();
        track = view.getString("motion-track", "");
        transform = placement.transform();
        if (view.getBoolean("mirror-x", false)) transform.scale(-1, 1, 1);
        val animation = view.getString("clip", preset.getString("clip", ""));
        clip = animation.isEmpty() ? null : asset.clip(animation);
        if (!animation.isEmpty() && clip == null) throw new IllegalArgumentException("Missing view clip");
    }

    ViewData(@NonNull ViewData base, @NonNull AnimationClip selected) {
        id = base.id;
        part = base.part;
        asset = base.asset;
        mask = base.mask;
        maskIndex = base.maskIndex;
        glow = base.glow;
        transform = base.transform;
        locator = base.locator;
        maskBone = base.maskBone;
        palm = base.palm;
        support = base.support;
        reach = base.reach;
        clip = selected;
        track = base.track;
    }

    @Nullable ModelView withClip(@NonNull String name) {
        if (variants == null) variants = new java.util.HashMap<>();
        var variant = variants.get(name);
        if (variant != null) return variant;
        val selected = asset.clip(name);
        if (selected == null) return null;
        if (variants.size() >= 256) variants.clear();
        variant = new ModelView(this, selected);
        variants.put(name, variant);
        return variant;
    }
}
