package pers.neige.engine.client.platform;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.function.BiConsumer;
import lombok.Getter;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import pers.neige.engine.client.effect.world.TileSnapshot;
import pers.neige.engine.client.effect.camera.CameraHooks;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Quaternionf;
import pers.neige.engine.client.effect.world.WorldEffects;

/** Forge extracts and draws synchronously. All snapshots belong to one world render, including nested renders. */
public final class WorldFrame {
    public record ContextKey<T>(@NonNull ResourceLocation id) {}

    public static final class View {
        public final @NonNull Vec3 pos;
        public final @NonNull Quaternionf orientation;
        View(@NonNull Camera camera) {
            pos = camera.getPosition();
            // Forge setAnglesInternal updates yaw and pitch without updating Camera.rotation().
            // The shared pose faces the observer (+Z), inverse to the world view rotation.
            orientation = new Quaternionf().rotationYXZ((float) Math.toRadians(180 - camera.getYRot()),
                (float) Math.toRadians(-camera.getXRot()), (float) Math.toRadians(-CameraHooks.roll()));
        }
    }

    private static @Nullable WorldEffects effects;
    public static void bind(@NonNull WorldEffects world) { effects = world; }
    public static @Nullable WorldEffects effects() { return effects; }

    @Getter private final @NonNull ClientLevel level;
    @Getter private final @NonNull Camera camera;
    @Getter private final @NonNull PoseStack poseStack;
    @Getter private final float partialTick;
    public final @NonNull View cameraRenderState;
    private final @NonNull Map<ContextKey<?>, Object> values = new IdentityHashMap<>();
    private final MultiBufferSource.@NonNull BufferSource buffers = Minecraft.getInstance().renderBuffers().bufferSource();
    private boolean pending;

    public WorldFrame(@NonNull RenderLevelStageEvent event, @NonNull ClientLevel level) {
        this.level = level;
        camera = event.getCamera();
        poseStack = event.getPoseStack();
        partialTick = event.getPartialTick();
        cameraRenderState = new View(camera);
    }

    public @NonNull WorldFrame getRenderState() { return this; }
    public @NonNull WorldFrame getLevelRenderState() { return this; }
    public @NonNull WorldFrame getSubmitNodeCollector() { return this; }

    public <T> void setRenderData(@NonNull ContextKey<T> key, @NonNull T value) { values.put(key, value); }
    @SuppressWarnings("unchecked")
    public <T> @Nullable T getRenderData(@NonNull ContextKey<T> key) { return (T) values.get(key); }

    public void submitCustomGeometry(@NonNull PoseStack pose, @NonNull RenderType type,
                                     @NonNull BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
        pending = true;
        draw(buffers, pose, type, draw);
    }

    public static void draw(@NonNull MultiBufferSource buffers, @NonNull PoseStack pose, @NonNull RenderType type,
                            @NonNull BiConsumer<PoseStack.Pose, VertexConsumer> draw) {
        draw.accept(pose.last(), buffers.getBuffer(type));
    }

    public void submitMovingBlock(@NonNull PoseStack pose, @NonNull TileSnapshot tile, int outline) {
        pending = true;
        val mc = Minecraft.getInstance();
        mc.getBlockRenderer().renderSingleBlock(tile.blockState, pose, buffers, LevelRenderer.getLightColor(level, tile.blockPos),
            OverlayTexture.NO_OVERLAY, level.getModelDataManager().getAt(tile.blockPos), null);
    }

    public void finish() { if (pending) buffers.endBatch(); }
}
