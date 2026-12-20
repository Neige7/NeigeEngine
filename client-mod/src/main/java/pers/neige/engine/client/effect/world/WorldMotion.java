package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.io.IOException;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.nbt.NbtCompound;

/** Per-playback state. The render thread receives only a snapshot and a metrics sink. */
abstract class WorldMotion extends WorldEffects.Instance {
    @FunctionalInterface
    interface Draw {
        void submit(@NonNull SubmitCustomGeometryEvent event);
    }

    final @NonNull ClientLevel level;
    private final double rangeSquared;

    WorldMotion(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request, int duration) {
        this(id, preset, request, duration, "");
    }

    WorldMotion(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request, int duration,
                @NonNull String locator) {
        super(id, null, preset, request, duration, locator);
        level = java.util.Objects.requireNonNull(Minecraft.getInstance().level);
        double range = Math.clamp(preset.getDouble("render-range", 128), 1, 128);
        rangeSquared = range * range;
        if (anchor(1) == null) throw new IllegalArgumentException("Motion target unavailable");
    }

    final @Nullable Vec3 anchor(float partial) {
        if (Minecraft.getInstance().level != level) return null;
        if (target == null) return origin.add(offset);
        val entity = pers.neige.engine.client.platform.ClientAccess.entity(level, target);
        return entity == null || !entity.isAlive() || entity.isInvisible() ? null : entity.getPosition(partial).add(offset);
    }

    boolean update() {
        return anchor(1) != null;
    }

    void refresh() throws IOException {}

    @Nullable Draw extract(@NonNull Vec3 camera, float partial) {
        val position = anchor(partial);
        if (position == null || !(position.distanceToSqr(camera) <= rangeSquared)) return null;
        return snapshot(position, camera, age + partial);
    }

    abstract @Nullable Draw snapshot(@NonNull Vec3 position, @NonNull Vec3 camera, float tick);

    abstract void describe(@NonNull JsonObject state);
}
