package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.util.UUID;
import java.util.function.Function;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.common.nbt.NbtCompound;

final class EntityTrail extends WorldMotion {
    private final @NonNull TrailPath path;
    private final @NonNull Identifier texture;
    private final double width;
    private final int color;
    private final @NonNull Function<UUID, @Nullable LivingModel> models;
    private final @Nullable LivingModel actor;
    private @Nullable HumanoidArm mainArm;
    private @Nullable InteractionHand activeHand;
    private @NonNull ItemStack main = ItemStack.EMPTY;
    private @NonNull ItemStack off = ItemStack.EMPTY;

    EntityTrail(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request, int duration,
                @NonNull Function<UUID, @Nullable LivingModel> models) throws IOException {
        super(id, preset, selfIfUnbound(request), duration, preset.getString("locator", ""));
        if (target == null) throw new IllegalArgumentException("Trail needs entity");
        this.models = models;
        actor = preset.contains("locator") ? models.apply(target) : null;
        if (preset.contains("locator") && (locator.isBlank() || actor == null)) {
            throw new IllegalArgumentException("Trail needs an active model and locator");
        }
        path = new TrailPath(preset);
        width = Math.clamp(preset.getDouble("width", 0.25), 0.01, 8);
        color = preset.getInt("color", 0xff83eaff);
        texture = Identifier.parse(preset.getString("texture", "minecraft:textures/block/white_concrete.png"));
        refresh();
        if (!update()) throw new IllegalArgumentException("Trail anchor unavailable");
    }

    private static @NonNull NbtCompound selfIfUnbound(@NonNull NbtCompound request) {
        if (request.contains("target") || request.contains("x")) return request;
        return new NbtCompound().putString("target", Minecraft.getInstance().player.getUUID().toString());
    }

    @Override void refresh() throws IOException {
        if (Minecraft.getInstance().getResourceManager().getResource(texture).isEmpty()) throw new IOException("Missing trail texture");
        if (actor != null) path.reset();
    }

    @Override boolean update() {
        val pos = anchor(1);
        if (pos == null) return false;
        if (actor == null) {
            path.sample(age, pos.x, pos.y, pos.z);
            return true;
        }
        if (models.apply(target) != actor || !(pers.neige.engine.client.platform.ClientAccess.entity(level, target) instanceof LivingEntity living)
            || living.getId() != actor.entityId || !LivingModel.visible(living)) return false;
        // Use the same end-of-tick pose, yaw and position for the model and both offsets.
        val transform = actor.transform(locator, 1);
        if (transform == null) return false;
        val hand = living.isUsingItem() ? living.getUsedItemHand()
            : living.isSwinging() ? living.getCurrentSwing().hand() : InteractionHand.MAIN_HAND;
        if (mainArm != living.getMainArm() || activeHand != hand
            || !ItemStack.isSameItemSameComponents(main, living.getMainHandItem())
            || !ItemStack.isSameItemSameComponents(off, living.getOffhandItem())) {
            path.reset();
            mainArm = living.getMainArm();
            activeHand = hand;
            main = living.getMainHandItem().copy();
            off = living.getOffhandItem().copy();
        }
        val shift = actor.rotatedOffset(living, 1);
        transform.translateLocal((float) shift.x, (float) shift.y, (float) shift.z);
        path.sampleLocator(age, pos.x, pos.y, pos.z, transform);
        if (path.points().size() < 2) metrics.vertices = 0;
        return true;
    }

    @Override @Nullable Draw snapshot(@NonNull Vec3 position, @NonNull Vec3 camera, float tick) {
        val points = path.points();
        if (points.size() < 2 || actor != null && models.apply(target) != actor) {
            metrics.vertices = 0;
            return null;
        }
        val asset = texture;
        val output = metrics;
        val endpoint = actor == null ? position : point(points.get(points.size() - 1));
        val strip = new Edge[points.size()];
        Vec3 previous = null;
        for (int i = 0; i < strip.length; i++) {
            val sample = points.get(i);
            val pos = point(sample);
            val start = point(points.get(Math.max(0, i - 1)));
            val end = point(points.get(Math.min(strip.length - 1, i + 1)));
            val tangent = end.subtract(start);
            var side = tangent.cross(camera.subtract(pos)).normalize();
            if (side.lengthSqr() < 1.0e-6) side = previous == null ? new Vec3(1, 0, 0) : previous;
            else if (previous != null && side.dot(previous) < 0) side = side.scale(-1);
            previous = side;
            float fade = path.opacity(sample, tick);
            val shift = side.scale(0.5 * width * fade);
            val local = pos.subtract(position);
            int tint = ((int) ((color >>> 24) * fade) << 24) | (color & 0xffffff);
            strip[i] = new Edge(local.add(shift), local.subtract(shift), (float) i / (strip.length - 1), tint);
        }
        return event -> {
            val stack = event.getPoseStack();
            stack.pushPose();
            try {
                output.submitted++;
                val relative = position.subtract(event.getLevelRenderState().cameraRenderState.pos);
                stack.translate(relative.x, relative.y, relative.z);
                event.getSubmitNodeCollector().submitCustomGeometry(stack, RenderTypes.entityTranslucentEmissive(asset), (pose, out) -> {
                    val matrix = new Matrix4f(pose.pose());
                    for (int i = 1; i < strip.length; i++) {
                        strip[i - 1].emit(matrix, out, true);
                        strip[i].emit(matrix, out, true);
                        strip[i].emit(matrix, out, false);
                        strip[i - 1].emit(matrix, out, false);
                    }
                    output.vertices = (strip.length - 1) * 4;
                    output.lastPosition = endpoint;
                    output.time = tick / 20;
                    output.frames++;
                });
            } finally {
                stack.popPose();
            }
        };
    }

    private static @NonNull Vec3 point(@NonNull TrailPath.Point p) {
        return new Vec3(p.x(), p.y(), p.z());
    }

    private record Edge(@NonNull Vec3 a, @NonNull Vec3 b, float u, int tint) {
        void emit(@NonNull Matrix4f matrix, @NonNull VertexConsumer out, boolean top) {
            val pos = top ? a : b;
            EffectAsset.vertex(matrix, out, (float) pos.x, (float) pos.y, (float) pos.z, u, top ? 0 : 1, tint, 0, 1, 0);
        }
    }

    @Override void describe(@NonNull JsonObject state) {
        state.addProperty("samples", path.points().size());
    }
}
