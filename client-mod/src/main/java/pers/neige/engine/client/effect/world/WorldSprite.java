package pers.neige.engine.client.effect.world;

import com.mojang.blaze3d.vertex.VertexConsumer;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.common.nbt.NbtCompound;

final class WorldSprite implements EffectAsset {
    private final @NonNull Identifier[] frames;
    private final int interval;
    private final boolean loop;
    private final float x, y, roll;

    WorldSprite(@NonNull NbtCompound data) {
        val list = data.getList("frames");
        if (list == null) frames = new Identifier[]{Identifier.parse(data.getString("texture", ""))};
        else {
            if (list.size() < 1 || list.size() > 256) throw new IllegalArgumentException("Invalid frame count");
            frames = new Identifier[list.size()];
            for (int i = 0; i < frames.length; i++) frames[i] = Identifier.parse(list.get(i).asString(""));
        }
        interval = Math.clamp(data.getInt("frame-ticks", 2), 1, 72000);
        loop = data.getBoolean("loop", true);
        x = (float) Math.clamp(data.getDouble("width", 1), 0.001, 64) / 2;
        y = (float) Math.clamp(data.getDouble("height", 1), 0.001, 64) / 2;
        roll = (float) Math.toRadians(data.getDouble("roll", 0));
    }

    public @NonNull Identifier texture() { return frames[0]; }
    boolean available(@NonNull java.util.function.Predicate<Identifier> exists) {
        for (val frame : frames) if (!exists.test(frame)) return false;
        return true;
    }

    boolean animated() { return frames.length > 1; }

    int frame(float time) {
        int index = (int) (time * 20 / interval);
        return loop ? index % frames.length : Math.min(frames.length - 1, index);
    }

    @NonNull RenderType renderType(int index) {
        return RenderTypes.entityTranslucentEmissive(frames[index]);
    }

    public int draw(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time,
                    @Nullable AnimationClip clip, @NonNull Quaternionfc orientation) {
        pose.rotate(orientation).rotateZ(roll);
        return drawPlane(pose, out, 0, 0, 1);
    }

    int drawPlane(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float nx, float ny, float nz) {
        EffectAsset.vertex(pose, out, -x, -y, 0, 0, 1, -1, nx, ny, nz);
        EffectAsset.vertex(pose, out, x, -y, 0, 1, 1, -1, nx, ny, nz);
        EffectAsset.vertex(pose, out, x, y, 0, 1, 0, -1, nx, ny, nz);
        EffectAsset.vertex(pose, out, -x, y, 0, 0, 0, -1, nx, ny, nz);
        return 4;
    }
}
