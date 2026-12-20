package pers.neige.engine.client.platform;

import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.client.event.RenderLevelStageEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Vector4f;

/** Use the exact scene projection, including view bob, FOV, roll and camera paths. */
public final class WorldProjection {
    private static final Matrix4f CLIP = new Matrix4f();
    private static @Nullable ClientLevel level;
    private static @NonNull Vec3 eye = Vec3.ZERO;

    private WorldProjection() {}

    public static void capture(@NonNull RenderLevelStageEvent event) {
        level = Minecraft.getInstance().level;
        eye = event.getCamera().getPosition();
        CLIP.set(event.getProjectionMatrix()).mul(event.getPoseStack().last().pose());
    }

    public static void clear() { level = null; }

    public static @NonNull Vec3 project(@NonNull Vec3 point) {
        if (level == null || level != Minecraft.getInstance().level) return new Vec3(0, 0, -1);
        val clip = CLIP.transform(new Vector4f((float) (point.x - eye.x), (float) (point.y - eye.y),
            (float) (point.z - eye.z), 1f));
        if (clip.w <= 0 || !clip.isFinite()) return new Vec3(0, 0, -1);
        return new Vec3(clip.x / clip.w, clip.y / clip.w, (clip.z / clip.w + 1) * .5);
    }
}
