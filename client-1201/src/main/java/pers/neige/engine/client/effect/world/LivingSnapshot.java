package pers.neige.engine.client.effect.world;

import java.util.IdentityHashMap;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.client.platform.WorldFrame.ContextKey;

/** Valid only between the renderer's push/pop pair. Do not modify equipment on the underlying entity. */
public final class LivingSnapshot {
    public interface Holder {
        @Nullable LivingSnapshot neigeengine$frame();
        void neigeengine$frame(@Nullable LivingSnapshot frame);
    }

    final boolean humanoid, isInvisible, isInvisibleToPlayer;
    final int lightCoords;
    final float partialTick, ageInTicks;
    float bodyRot;
    @Nullable HeldPose hold;

    public static float present(@NonNull LivingEntity entity, int field, float live) {
        val state = ((Holder)entity).neigeengine$frame();
        return state == null || state.hold == null ? live : state.hold.sample(field, live);
    }
    final double x, y, z;
    public @Nullable Component nameTag;
    @Nullable Component scoreText;
    @Nullable Vec3 passengerOffset;
    int hidden;
    private @Nullable Map<ContextKey<?>, Object> data;

    public LivingSnapshot(@NonNull LivingEntity entity, float partial, int light, boolean humanoid, boolean showName) {
        partialTick = partial;
        ageInTicks = entity.tickCount + partial;
        lightCoords = light;
        this.humanoid = humanoid;
        val pos = entity.getPosition(partial);
        x = pos.x;
        y = pos.y;
        z = pos.z;
        bodyRot = Mth.rotLerp(partial, entity.yBodyRotO, entity.yBodyRot);
        isInvisible = entity.isInvisible();
        val player = Minecraft.getInstance().player;
        isInvisibleToPlayer = player != null && entity.isInvisibleTo(player);
        nameTag = showName ? entity.getDisplayName() : null;
    }

    <T> void setRenderData(@NonNull ContextKey<T> key, @NonNull T value) {
        if (data == null) data = new IdentityHashMap<>();
        data.put(key, value);
    }

    @SuppressWarnings("unchecked")
    <T> @Nullable T getRenderData(@NonNull ContextKey<T> key) { return data == null ? null : (T) data.get(key); }
}
