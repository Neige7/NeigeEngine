package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.media.MediaManager;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.GifFacing;

final class WorldGif extends WorldMotion {
    private final @NonNull WorldSprite quad;
    private final @NonNull GifPlane plane;
    // Render callback scratch only. Never expose it to extraction or the state reader.
    private final @NonNull Matrix4f drawPose = new Matrix4f();
    private final @NonNull MediaManager media;
    private final boolean loop;

    WorldGif(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request, int duration) throws IOException {
        super(id, preset, request, duration);
        plane = new GifPlane(GifFacing.parse(preset.toJava()));
        quad = new WorldSprite(preset);
        val mc = Minecraft.getInstance();
        media = new MediaManager(mc.getResourceManager(), mc.getTextureManager(), ignored -> {});
        loop = preset.getBoolean("loop", true);
        refresh();
    }

    @Override void refresh() throws IOException {
        media.close();
        val texture = quad.texture();
        if (preset.contains("frames") || !texture.getPath().endsWith(".gif") || texture.getPath().contains("..")
            || media.getResources().getResource(texture).isEmpty()) throw new IOException("Missing GIF");
    }

    @Override boolean update() {
        if ("error".equals(media.status(id))) throw new IllegalStateException("GIF decode failed");
        return super.update();
    }

    @Override @Nullable Draw snapshot(@NonNull Vec3 position, @NonNull Vec3 camera, float tick) {
        val texture = media.texture(id, "world-gif", quad.texture().toString(), loop, true);
        if (texture == null) return null;
        val index = media.frameIndex(id);
        val sprite = quad;
        val facing = plane;
        val matrix = drawPose;
        val output = metrics;
        return event -> {
            val stack = event.getPoseStack();
            val view = event.getLevelRenderState().cameraRenderState;
            stack.pushPose();
            try {
                val relative = position.subtract(view.pos);
                stack.translate(relative.x, relative.y, relative.z);
                output.submitted++;
                event.getSubmitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityTranslucentEmissive(texture), (pose, out) -> {
                    val axes = facing.axes(view.orientation);
                    output.vertices = sprite.drawPlane(pose.pose().mul(axes, matrix), out, axes.m20(), axes.m21(), axes.m22());
                    facing.rendered(axes);
                    output.spriteFrame = index;
                    output.lastPosition = position;
                    output.time = tick / 20;
                    output.frames++;
                });
            } finally {
                stack.popPose();
            }
        };
    }

    @Override void describe(@NonNull JsonObject state) {
        state.addProperty("media-status", media.status(id));
        plane.describe(state);
    }

    @Override void close() {
        media.close();
        super.close();
    }
}
