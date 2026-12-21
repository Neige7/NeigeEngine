package pers.neige.engine.client.effect.particle;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.vertex.VertexConsumer;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionfc;
import org.joml.Vector3f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.client.effect.world.WorldEffects;
import pers.neige.engine.common.nbt.NbtCompound;

/** Numeric Bedrock data is compiled once. Per-emitter state lives on the client thread. */
public final class BedrockParticles implements EffectAsset {
    private static final int MAX_JSON = 128 * 1024;
    final @NonNull ParticleTexture material;
    final @NonNull ParticleEmitter emitter;
    final @NonNull ParticleAppearance appearance;
    private final boolean blockUnits;

    public BedrockParticles(@NonNull NbtCompound config) throws IOException {
        blockUnits = config.getBoolean("locator-block-units", false);
        val path = config.getString("particle", "");
        if (!path.endsWith(".json") || path.contains("..")) throw new IOException("Invalid particle resource");
        JsonObject effect;
        try (val input = Minecraft.getInstance().getResourceManager().open(Identifier.parse(path))) {
            effect = read(input);
        }
        val render = effect.getAsJsonObject("description").getAsJsonObject("basic_render_parameters");
        var texture = config.getString("texture", render.get("texture").getAsString());
        if (!texture.contains(":")) texture = "neigeengine:" + texture;
        material = new ParticleTexture(texture.endsWith(".png") ? texture : texture + ".png");
        emitter = new ParticleEmitter(effect.getAsJsonObject("components"));
        appearance = new ParticleAppearance(effect, emitter.life, emitter.active);
    }

    static @NonNull JsonObject read(@NonNull InputStream input) throws IOException {
        val bytes = input.readNBytes(MAX_JSON + 1);
        if (bytes.length > MAX_JSON) throw new IOException("Particle file too large");
        val root = JsonParser.parseString(new String(bytes, StandardCharsets.UTF_8)).getAsJsonObject();
        if (!root.has("particle_effect")) throw new IOException("Missing particle effect");
        return root.getAsJsonObject("particle_effect");
    }

    public @NonNull Identifier texture() { return material.id; }

    public @NonNull RenderType renderType() { return RenderTypes.entityTranslucentEmissive(texture()); }

    public int draw(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time, @Nullable AnimationClip clip,
                    @NonNull Quaternionfc orientation) {
        return drawAt(pose, out, time, orientation, null, null);
    }

    /** Local non-colliding emitters can be rendered analytically without allocating individual bodies. */
    public boolean rotate() { return emitter.rotate; }
    public @NonNull Matrix4f locator(@NonNull Matrix4f transform) {
        // The locator's translation is already in blocks. Undo only the model pixel conversion.
        return blockUnits ? new Matrix4f(transform).scale(16) : transform;
    }
    public void retain() { material.retain(); }
    public void release() { material.release(); }
    public boolean used() { return material.used(); }
    public static void invalidateTextures() { ParticleTexture.invalidate(); }

    public static void describeTextures(@NonNull JsonObject data) {
        data.addProperty("particle-textures", ParticleTexture.textures);
        data.addProperty("particle-pixels", ParticleTexture.pixels);
    }

    public void describe(@NonNull JsonObject item, float time) {
        item.addProperty("emitter-shape", emitter.shape);
        item.addProperty("emitter-cycle", emitter.cycle(time));
        item.addProperty("emitter-limit", emitter.limit);
        item.addProperty("local-position", emitter.local);
        item.addProperty("local-rotation", emitter.rotate);
        item.addProperty("particle-curves", appearance.curves);
        item.addProperty("particle-fallback", material.fallback);
    }

    public boolean needsBodies() {
        return emitter.collision != null || !emitter.local || !emitter.rotate || emitter.inherit;
    }

    public int drawAt(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time, @NonNull Quaternionfc orientation,
               @Nullable Matrix4f locator, @Nullable WorldEffects.Metrics metrics) {
        int end = emitter.end(time);
        int count = 0;
        val billboard = new Matrix4f();
        val eye = appearance.facing.eye(pose, orientation);
        val position = new Vector3f();
        val velocity = new Vector3f();
        float elapsed = time - emitter.cycle(time) * emitter.period;
        for (int i = Math.max(0, end - emitter.limit); i < end; i++) {
            float age = time - emitter.birth(i);
            val seed = emitter.seeds[i % emitter.limit];
            if (age < 0 || age >= seed.life()) continue;
            position.set(seed.offset());
            velocity.set(seed.velocity());
            if (emitter.path != null) path(position, velocity, seed, age, elapsed, locator);
            else {
                if (locator != null) {
                    locator.transformDirection(position);
                    locator.transformDirection(velocity);
                }
                move(position, velocity, seed, age);
                customDirection(velocity, seed, age, elapsed, locator);
            }
            billboard.set(pose).translate(position);
            appearance.facing.orient(billboard, eye, orientation, position.x, position.y, position.z,
                velocity.x, velocity.y, velocity.z);
            quad(billboard, out, age, elapsed, seed, count == 0 ? metrics : null, position.x, position.y, position.z);
            count += 4;
        }
        return count;
    }

    private void path(@NonNull Vector3f position, @NonNull Vector3f velocity, ParticleEmitter.@NonNull Seed seed,
                      float age, float elapsed, @Nullable Matrix4f locator) {
        val facing = appearance.facing;
        emitter.path.sample(age, elapsed, seed, position, velocity, facing.directional && facing.custom == null);
        if (locator != null) {
            locator.transformDirection(position);
            locator.transformDirection(velocity);
        }
        customDirection(velocity, seed, age, elapsed, locator);
    }

    private void customDirection(@NonNull Vector3f velocity, ParticleEmitter.@NonNull Seed seed,
                                 float age, float elapsed, @Nullable Matrix4f locator) {
        val direction = appearance.facing.custom;
        if (direction == null) return;
        direction.at(age, elapsed, seed.life(), seed.id(), velocity);
        if (locator != null) locator.transformDirection(velocity);
    }

    private void move(@NonNull Vector3f position, @NonNull Vector3f velocity, ParticleEmitter.@NonNull Seed seed, float age) {
        float d = emitter.drag;
        float speedTime = d < 0.0001f ? age : (float) (-Math.expm1(-d * age) / d);
        float gravityTime = d < 0.0001f ? age * age * 0.5f : (age - speedTime) / d;
        position.fma(speedTime, velocity).fma(gravityTime, seed.acceleration());
        if (appearance.facing.directional) velocity.mul(1 - d * speedTime).fma(speedTime, seed.acceleration());
    }

    private void quad(@NonNull Matrix4f billboard, @NonNull VertexConsumer out, float age, float elapsed,
                      ParticleEmitter.@NonNull Seed seed, @Nullable WorldEffects.Metrics metrics, float x, float y, float z) {
        val uv = material.fallback.isEmpty() ? appearance.sheet : ParticleAppearance.Sheet.FULL;
        int frame = uv.frame(age, seed.life());
        float u = uv.u(frame, age, elapsed, seed.life(), seed.id());
        float v = uv.v(frame, age, elapsed, seed.life(), seed.id());
        float w = Math.clamp(appearance.width.at(age, elapsed, seed.life(), seed.id()), 0, 16);
        float h = Math.clamp(appearance.height.at(age, elapsed, seed.life(), seed.id()), 0, 16);
        int color = appearance.color(age, elapsed, seed.life(), seed.id());
        if (metrics != null) {
            metrics.particle(frame, w, color, new Vec3(x, y, z));
        }
        float rotation = emitter.path != null && emitter.path.rotation() != null
            ? emitter.path.rotation().at(age, elapsed, seed.life(), seed.id()) : seed.rotation() + age * seed.spin();
        if (rotation != 0) billboard.rotateZ((float) Math.toRadians(rotation % 360));
        EffectAsset.vertex(billboard, out, -w, -h, 0, u, v + uv.height(), color, 0, 1, 0);
        EffectAsset.vertex(billboard, out, w, -h, 0, u + uv.width(), v + uv.height(), color, 0, 1, 0);
        EffectAsset.vertex(billboard, out, w, h, 0, u + uv.width(), v, color, 0, 1, 0);
        EffectAsset.vertex(billboard, out, -w, h, 0, u, v, color, 0, 1, 0);
    }

    public final class Simulation {
        private final @NonNull Body[] bodies = new Body[emitter.limit];
        private @Nullable Vec3 previousOrigin;
        private float previousTime;
        private int contacts, expired, steps, dropped;

        public void describe(@NonNull JsonObject item) {
            item.addProperty("dropped", dropped);
            item.addProperty("collisions", contacts);
            item.addProperty("expired-on-contact", expired);
            item.addProperty("motion-steps", steps);
        }

        public @NonNull EffectAsset extract(@NonNull Level level, @NonNull Vec3 origin, float time, @Nullable Matrix4f locator,
                                  int @NonNull [] budget, @NonNull WorldEffects.Metrics metrics) {
            int end = emitter.end(time);
            int start = Math.max(0, end - emitter.limit);
            val positions = new float[(end - start) * Snapshot.STRIDE];
            float elapsed = time - emitter.cycle(time) * emitter.period;
            int count = 0;
            val inherited = previousOrigin != null && emitter.inherit && time > previousTime
                ? origin.subtract(previousOrigin).scale(1 / (time - previousTime)) : Vec3.ZERO;
            previousOrigin = origin;
            previousTime = time;
            val offset = new Vector3f();
            val velocity = new Vector3f();
            for (int i = start; i < end; i++) {
                float age = time - emitter.birth(i);
                int slot = i % emitter.limit;
                var body = bodies[slot];
                val seed = emitter.seeds[slot];
                if (age < 0 || age >= seed.life()) continue;
                if (body == null || body.index != i) {
                    offset.set(seed.offset());
                    velocity.set(seed.velocity());
                    if (locator != null) {
                        locator.transformDirection(offset);
                        locator.transformDirection(velocity);
                    }
                    val axis = new Vec3(velocity.x, velocity.y, velocity.z).add(inherited);
                    bodies[slot] = body = new Body(i, origin, new Vec3(offset.x, offset.y, offset.z),
                        axis.lengthSqr() > 6400 ? axis.normalize().scale(80) : axis);
                    if (!emitter.rotate && locator != null && (emitter.path != null || appearance.facing.custom != null)) {
                        body.orientation = new Matrix4f(locator);
                    }
                }
                if (body.velocity == null) continue;
                if (emitter.collision == null) {
                    offset.set((float) body.offset.x, (float) body.offset.y, (float) body.offset.z);
                    velocity.set((float) body.velocity.x, (float) body.velocity.y, (float) body.velocity.z);
                    if (emitter.rotate && locator != null) {
                        locator.transformDirection(offset.set(seed.offset()));
                        if (!emitter.inherit) locator.transformDirection(velocity.set(seed.velocity()));
                    }
                    val basis = emitter.rotate ? locator : body.orientation;
                    if (emitter.path != null) path(offset, velocity, seed, age, elapsed, basis);
                    else {
                        move(offset, velocity, seed, age);
                        customDirection(velocity, seed, age, elapsed, basis);
                    }
                    if (!emitter.local) offset.add((float) (body.origin.x - origin.x),
                        (float) (body.origin.y - origin.y), (float) (body.origin.z - origin.z));
                } else {
                    if (emitter.local && !body.origin.equals(origin)) {
                        val delta = origin.subtract(body.origin);
                        body.previous = body.previous.add(delta);
                        body.position = body.position.add(delta);
                        body.origin = origin;
                    }
                    int tick = (int) (age * 20);
                    if (tick - body.tick >= 4) {
                        body.velocity = null;
                        dropped++;
                    }
                    while (body.velocity != null && body.tick <= tick && budget[0] > 0) {
                        budget[0]--;
                        advance(body, level, emitter.collision);
                    }
                    if (body.velocity == null) continue;
                    val p = body.previous.lerp(body.position, Math.clamp(age * 20 - body.tick + 1, 0, 1)).subtract(origin);
                    offset.set((float) p.x, (float) p.y, (float) p.z);
                    velocity.set((float) body.velocity.x, (float) body.velocity.y, (float) body.velocity.z);
                    customDirection(velocity, seed, age, elapsed, emitter.rotate ? locator : body.orientation);
                }
                positions[count++] = offset.x;
                positions[count++] = offset.y;
                positions[count++] = offset.z;
                positions[count++] = age;
                positions[count++] = slot;
                positions[count++] = velocity.x;
                positions[count++] = velocity.y;
                positions[count++] = velocity.z;
            }
            return new Snapshot(BedrockParticles.this, positions, count, metrics);
        }

        private void advance(@NonNull Body body, @NonNull Level level, @NonNull ParticleCollision collision) {
            body.tick++;
            steps++;
            val force = emitter.seeds[body.index % emitter.limit].acceleration();
            val gravity = new Vec3(force.x, force.y, force.z).scale(0.05);
            val step = body.velocity.add(gravity.scale(0.5)).scale(0.05);
            double size = collision.radius() * 2;
            val box = AABB.ofSize(body.position, size, size, size);
            val swept = box.expandTowards(step);
            for (int x = (int) Math.floor(swept.minX) >> 4; x <= (int) Math.floor(swept.maxX) >> 4; x++) {
                for (int z = (int) Math.floor(swept.minZ) >> 4; z <= (int) Math.floor(swept.maxZ) >> 4; z++) {
                    if (level.getChunkSource().getChunk(x, z, ChunkStatus.FULL, false) == null) {
                        body.velocity = null;
                        dropped++;
                        return;
                    }
                }
            }
            val allowed = Entity.collideBoundingBox(CollisionContext.empty(), step, box, level, List.of());
            body.previous = body.position;
            body.position = body.position.add(allowed);
            val v = body.velocity.add(gravity).scale(Math.exp(-0.05 * emitter.drag));
            if (step.x != allowed.x || step.y != allowed.y || step.z != allowed.z) {
                contacts++;
                val bounce = collision.rebound(v.x, v.y, v.z, step.x != allowed.x, step.y != allowed.y, step.z != allowed.z);
                if (bounce == null) expired++;
                body.velocity = bounce == null ? null : new Vec3(bounce.x, bounce.y, bounce.z);
            } else body.velocity = v.lengthSqr() > 6400 ? v.normalize().scale(80) : v;
        }
    }

    private static final class Body {
        final int index;
        int tick;
        @NonNull Vec3 origin, offset, previous, position;
        @Nullable Vec3 velocity;
        @Nullable Matrix4f orientation;

        Body(int index, @NonNull Vec3 origin, @NonNull Vec3 offset, @NonNull Vec3 velocity) {
            this.index = index;
            this.origin = origin;
            this.offset = offset;
            previous = position = origin.add(offset);
            this.velocity = velocity;
        }
    }

    private record Snapshot(@NonNull BedrockParticles source, float @NonNull [] positions, int size,
                            WorldEffects.@NonNull Metrics metrics) implements EffectAsset {
        // XYZ, age, seed slot and the three components of the billboard direction.
        private static final int STRIDE = 8;
        public @NonNull Identifier texture() { return source.texture(); }
        public @NonNull RenderType renderType() { return source.renderType(); }

        public int draw(@NonNull Matrix4f pose, @NonNull VertexConsumer out, float time, @Nullable AnimationClip clip,
                        @NonNull Quaternionfc orientation) {
            val billboard = new Matrix4f();
            float elapsed = time - source.emitter.cycle(time) * source.emitter.period;
            val facing = source.appearance.facing;
            val eye = facing.eye(pose, orientation);
            for (int i = 0; i < size; i += STRIDE) {
                billboard.set(pose).translate(positions[i], positions[i + 1], positions[i + 2]);
                facing.orient(billboard, eye, orientation, positions[i], positions[i + 1], positions[i + 2],
                    positions[i + 5], positions[i + 6], positions[i + 7]);
                source.quad(billboard, out, positions[i + 3], elapsed, source.emitter.seeds[(int) positions[i + 4]], i == 0 ? metrics : null,
                    positions[i], positions[i + 1], positions[i + 2]);
            }
            return size / STRIDE * 4;
        }
    }
}
