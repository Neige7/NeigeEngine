package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.io.IOException;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.context.ContextKey;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RenderShape;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.entity.EntityTypeTest;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.ExtractLevelRenderStateEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.effect.EffectAsset;
import pers.neige.engine.client.effect.block.BlockMeshMask;
import pers.neige.engine.client.effect.block.BlockModelIndex;
import pers.neige.engine.client.effect.particle.BedrockParticles;
import pers.neige.engine.client.effect.world.EffectFactories.Registration;
import pers.neige.engine.client.entity.ClientEntityView;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ScenePlacement;
import pers.neige.engine.common.network.BlockAnimationCommand;
import pers.neige.engine.common.network.BlockModelCommand;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.common.network.LayerCommand;
import pers.neige.engine.common.network.PlayerControlCommand;
import pers.neige.engine.common.network.WeaponActionCommand;
import pers.neige.engine.client.effect.Molang;

public final class WorldEffects {
    private static final @NonNull ContextKey<List<Frame>> FRAMES =
        new ContextKey<>(Identifier.fromNamespaceAndPath("neigeengine", "effects"));
    private static final @NonNull ContextKey<List<WorldMotion.Draw>> MOTION =
        new ContextKey<>(Identifier.fromNamespaceAndPath("neigeengine", "world_motion"));

    public static final class Metrics {
        public void particle(int frame, float width, int color, @NonNull Vec3 offset) {
            particleFrame = frame;
            particleWidth = width;
            particleColor = color;
            particleOffset = offset;
        }

        volatile int particleFrame, particleColor;
        volatile float particleWidth;
        volatile @Nullable Vec3 particleOffset;
        volatile @NonNull Map<String, ModelPose> layers = Map.of();
        volatile int handItems;
        volatile int leftArmFrames, rightArmFrames, armVertices;
        volatile boolean nameVisible;
        volatile int submitted;
        volatile int frames;
        volatile int blendedFrames;
        volatile int vertices, emissiveVertices;
        volatile float time;
        volatile int spriteFrame;
        volatile int liftedBlocks;
        volatile @Nullable Vec3 lastPosition;
    }

    private record Frame(@NonNull EffectAsset asset, @NonNull Vec3 anchor, float time,
                         @Nullable AnimationClip clip, @NonNull Metrics metrics, @Nullable Matrix4f locator,
                         @Nullable ModelPose modelPose, @Nullable EffectAssets<Registration, EffectAsset>.Lease owner, boolean placed) {}

    enum Scope { BASE, WEAPON, PROJECTILE }

    static class Instance {
        Scope scope = Scope.BASE;

        boolean closeScope(Scope expected) {
            if (scope != expected) return false;
            close();
            return true;
        }

        final @NonNull String id;
        final @NonNull Vec3 origin;
        final boolean fixed;
        final @Nullable UUID target;
        final @NonNull Vec3 offset;
        final int duration;
        final int defaultBlendTicks;
        float blendTicks, playbackRate = 1f;
        final @Nullable ScenePlacement placement;
        @Nullable Map<String, BoneBlend.Pose> outgoing;
        final @NonNull NbtCompound preset;
        final @Nullable NbtCompound states;
        final @Nullable ActorStates actorStates;
        final @NonNull String locator;
        final @NonNull List<Instance> children = new ArrayList<>();
        @Nullable EffectAsset asset;
        @Nullable EffectAssets<Registration, EffectAsset>.Lease owner;
        @Nullable BedrockParticles.Simulation simulation;
        @Nullable ParticleAnchor detached;
        @Nullable SceneSound sound;
        @NonNull Metrics metrics = new Metrics();
        @NonNull String clipName = "";
        // Automatic states retain the complete selector (e.g. walk@1.5), not just the resolved clip.
        @NonNull String requestedClip = "";
        @Nullable AnimationClip clip;
        Molang.@Nullable Query query;
        Molang.@Nullable Variables variables;
        private float previousFrame = Float.NaN, frameDuration;
        int age, clipStart, eventCount;
        boolean automatic;
        final boolean scoped, followYaw, showFirstPerson;
        final int renderRange;
        float lastYaw;
        boolean hiddenInView;
        boolean linked;

        Instance(@NonNull String id, @Nullable EffectAsset asset, @NonNull NbtCompound preset,
                 @NonNull NbtCompound request, int duration, @NonNull String locator) {
            this.id = id;
            this.asset = asset;
            this.preset = preset;
            this.locator = locator;
            if (asset == null && "sound".equals(preset.getString("type", ""))) sound = new SceneSound(preset);
            placement = request.contains("instance") ? ScenePlacement.read(request) : null;
            this.duration = placement == null ? duration : placement.ticks();
            blendTicks = defaultBlendTicks = Math.clamp(preset.getInt("blend-ticks", 0), 0, 20);
            val player = Minecraft.getInstance().player;
            target = request.contains("target") ? UUID.fromString(request.getString("target", "")) : null;
            scoped = placement != null || target != null && preset.getBoolean("per-target", false);
            followYaw = target != null && asset instanceof BedrockModel && preset.getBoolean("follow-yaw", false);
            showFirstPerson = preset.getBoolean("show-in-first-person", true);
            renderRange = Math.clamp(preset.getInt("render-range", 128), 1, 128);
            fixed = request.contains("x");
            origin = fixed
                ? new Vec3(request.getDouble("x", 0), request.getDouble("y", 0), request.getDouble("z", 0))
                : player.getEyePosition().add(player.getLookAngle().scale(preset.getDouble("distance", 3)));
            var shift = new Vec3(preset.getDouble("offset-x", 0), preset.getDouble("offset-y", 0), preset.getDouble("offset-z", 0));
            offset = placement == null || target == null ? shift : shift.add(placement.x(), placement.y(), placement.z());
            states = target == null ? null : preset.getCompound("state-clips");
            actorStates = target != null && ActorStates.enabled(states, preset.getCompound("animation-layers"))
                ? new ActorStates() : null;
            automatic = states != null;
            if (!(this instanceof LivingModel)) animate(preset.getString("clip", ""));
            if (asset instanceof BedrockParticles particles) particles.retain();
        }

        float rotation(@Nullable Entity entity, float delta) {
            if (placement != null) {
                float base = (float) Math.toRadians(placement.yaw());
                return placement.followBody() && entity instanceof LivingEntity living ? base + LivingModel.yaw(living, delta) : base;
            }
            return followYaw && !(this instanceof LivingModel) && entity instanceof LivingEntity living
                ? LivingModel.yaw(living, delta) : 0f;
        }

        void close() {
            if (actorStates != null) actorStates.reset();
            if (owner != null) {
                owner.drop();
                owner = null;
            }
            if (asset instanceof BedrockParticles particles) {
                particles.release();
                asset = null;
                simulation = null;
            }
            if (sound != null) sound.close();
            children.forEach(Instance::close);
            children.clear();
        }

        @NonNull Object binding() {
            return placement == null ? SceneBinding.key(id, target, scoped) : new SceneBinding(id, placement.instance(), true);
        }

        @NonNull Vec3 travel(@NonNull Vec3 start, double ticks) {
            return placement == null ? start : start.add(placement.vx() * ticks, placement.vy() * ticks, placement.vz() * ticks);
        }

        @Nullable Matrix4f orient(@Nullable Matrix4f local, float yaw, boolean root) {
            if (placement == null) return root
                ? yaw == 0 ? null : new Matrix4f().rotationY(yaw)
                : SceneBinding.orient(local, yaw);
            var pose = new Matrix4f().rotationY(yaw)
                .rotateX((float) Math.toRadians(placement.pitch())).rotateZ((float) Math.toRadians(placement.roll()))
                .scale((float) placement.sx(), (float) placement.sy(), (float) placement.sz());
            return local == null ? pose : pose.mul(local);
        }

        private boolean closeRetired() {
            if (owner == null || !owner.retired()) return false;
            close();
            return true;
        }

        float time(float delta) {
            float seconds = (age - clipStart + delta) * playbackRate / 20f;
            return clip == null ? seconds : clip.time(seconds);
        }

        void snapshot(@Nullable Entity entity, float delta) {
            if (!(asset instanceof BedrockModel model) || !model.dynamic()) return;
            if (variables == null) variables = new Molang.Variables();
            if (!model.inputs.isEmpty()) {
                float frame = age + delta;
                if (frame != previousFrame) {
                    frameDuration = Float.isNaN(previousFrame) ? 0 : Math.max(0, frame - previousFrame) / 20;
                    if (model.frameTimes) variables.sampleTime(frameDuration);
                    previousFrame = frame;
                }
                variables.bind(MolangSnapshot.capture(model, this, entity, delta, frameDuration));
            }
            if (entity == null) {
                query = Molang.Query.clock((age + delta) / 20f);
                return;
            }
            val actor = entity instanceof LivingEntity living ? living : null;
            query = new Molang.Query((entity.tickCount + delta) / 20f,
                (float) Math.hypot(entity.getX() - entity.xo, entity.getZ() - entity.zo) * 20,
                (float) (entity.getY() - entity.yo) * 20, actor == null ? 0 : actor.getHealth(),
                actor == null ? 0 : actor.getMaxHealth(), actor == null ? entity.getYRot() : actor.getYHeadRot(),
                entity.getXRot(), actor == null ? entity.getYRot() : actor.yBodyRot,
                entity.onGround(), entity.isCrouching(), entity.isSprinting(), entity.isSwimming(), entity.isAlive());
        }

        @NonNull ModelPose modelPose(float delta) {
            return new ModelPose(clip, time(delta), blend(delta), java.util.Set.of(), clipName, Map.of(),
                0xF000F0, net.minecraft.client.renderer.texture.OverlayTexture.NO_OVERLAY, (age + delta) / 20f, query, variables);
        }

        @NonNull ModelPose eventPose(@NonNull AnimationClip animation, @NonNull String name, float at,
                                     @Nullable BoneBlend transition) {
            return new ModelPose(animation, at, transition, java.util.Set.of(), name, Map.of(),
                0, 0, age / 20f, query, variables);
        }

        @Nullable BoneBlend blend(float delta) {
            if (outgoing == null || age - clipStart + delta >= blendTicks) return null;
            return new BoneBlend(outgoing, (age - clipStart + delta) / blendTicks);
        }

        @Nullable Matrix4f transform(@NonNull String name, float delta) {
            if (name.isEmpty()) return null;
            if (asset instanceof BedrockModel model && clip != null) return model.locator(name, modelPose(delta));
            throw new IllegalArgumentException("Locator needs model animation");
        }

        private void sampleStates(@Nullable Entity entity) {
            if (actorStates == null) return;
            if (entity == null || !entity.isAlive()) {
                actorStates.reset();
                return;
            }
            if (actorStates.sampled(entity.getId(), entity.tickCount)) return;
            val living = entity instanceof LivingEntity actor ? actor : null;
            ActorStates.Surface surface;
            boolean flying = this instanceof LivingModel model && model.flight != null ? model.flight.flying()
                : entity instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().flying;
            if (entity.isPassenger() || entity.isInLiquid() || entity.isSwimming() || living != null && living.isFallFlying()
                || flying) {
                surface = ActorStates.Surface.BLOCKED;
            } else if (living != null && living.onClimbable()) surface = ActorStates.Surface.CLIMB;
            else surface = entity.onGround() ? ActorStates.Surface.GROUND : ActorStates.Surface.AIR;
            actorStates.sample(entity.getId(), entity.tickCount, surface, entity.getY(),
                living == null ? 0 : living.getHealth(), living == null ? 0 : living.getMaxHealth());
        }

        // Some vanilla mobs set swinging on receipt but never advance their swing timer.
        private boolean attacking(@NonNull LivingEntity living) {
            if (!living.isSwinging()) return false;
            val tick = ((SwingTracker) living).neigeengine$swingTick();
            return tick >= 0 && living.tickCount - tick < living.getCurrentSwing().durationTicks();
        }

        @NonNull String stateClip(@NonNull Entity entity, boolean attack) {
            return stateClip(entity, attack, states);
        }

        @NonNull String stateClip(@NonNull Entity entity, boolean attack, @NonNull NbtCompound states) {
            val idle = states.getString("idle", preset.getString("clip", ""));
            if (!entity.isAlive()) return states.getString("death", idle);
            if (entity instanceof LivingEntity living) {
                if (living.hurtTime > 0 && states.contains("hurt")) return states.getString("hurt", idle);
                if (attack && states.contains("attack")) return states.getString("attack", idle);
                if (living.isUsingItem() && states.contains("use")) return states.getString("use", idle);
            }
            val heading = ActorGait.heading(entity.getX() - entity.xo, entity.getZ() - entity.zo, entity.getYRot());
            val variant = ActorGait.special(states, heading, entity.isSprinting(), entity.isPassenger(),
                entity.isSwimming(), entity instanceof LivingEntity actor && actor.isFallFlying(),
                entity instanceof net.minecraft.world.entity.player.Player player && player.getAbilities().flying,
                entity.isCrouching());
            if (variant != null) return states.getString(variant, idle);
            if (actorStates != null) {
                val name = actorStates.choose(states, states == this.states);
                if (name != null) return name;
            }
            if (!entity.onGround() && states.contains("air")) return states.getString("air", idle);
            return ActorGait.ground(states, heading, entity.isSprinting(), idle);
        }

        void animate(@NonNull String name) {
            if (this instanceof LivingModel && asset instanceof BedrockModel model) {
                val playback = model.library.playback(name);
                val next = resolveClip(playback.name());
                float ticks = model.library.blend(playback.name(), defaultBlendTicks);
                val from = ticks > 0 && clip != null
                    ? BoneBlend.capture(clip, time(0), blend(0), model.dynamic() ? modelPose(0).context() : null) : null;
                applyClip(playback.name(), next, from);
                blendTicks = ticks;
                playbackRate = playback.rate();
            } else {
                applyClip(name, resolveClip(name), captureBlend());
            }
            requestedClip = name;
        }

        @Nullable AnimationClip resolveClip(@NonNull String name) {
            val next = asset == null ? null : asset.clip(name);
            if (!name.isEmpty() && next == null) throw new IllegalArgumentException("Unknown clip");
            return next;
        }

        @Nullable Map<String, BoneBlend.Pose> captureBlend() {
            return blendTicks > 0 && clip != null && asset instanceof BedrockModel model
                ? BoneBlend.capture(clip, time(0), blend(0), model.dynamic() ? modelPose(0).context() : null) : null;
        }

        void applyClip(@NonNull String name, @Nullable AnimationClip next, @Nullable Map<String, BoneBlend.Pose> from) {
            outgoing = from;
            children.removeIf(child -> child.closeScope(Scope.BASE));
            clip = next;
            simulation = null;
            clipName = name;
            if (this instanceof LivingModel actor) {
                pers.neige.engine.client.effect.screen.EntityGlow.animation(actor.entityId, name);
                pers.neige.engine.client.effect.camera.CameraImpact.animation(actor.entityId, name);
            }
            clipStart = age;
            metrics = new Metrics();
        }
    }

    static @Nullable LevelChunk loaded(@NonNull ClientLevel level, @NonNull BlockPos pos) {
        // Query the chunk cache directly to avoid the empty fallback chunk.
        return level.getChunkSource().getChunk(pos.getX() >> 4, pos.getZ() >> 4, ChunkStatus.FULL, false);
    }

    private static final class BlockInstance extends Instance {
        final @NonNull BlockPos pos;
        final @NonNull LevelChunk chunk;
        final @NonNull BlockState original;
        final @Nullable BlockMeshMask mask;
        @Nullable BlockModelIndex.Match<LevelChunk> selected;

        BlockInstance(@NonNull String id, @NonNull BedrockModel model, @NonNull NbtCompound preset,
                      @NonNull BlockPos pos, @NonNull LevelChunk chunk, boolean replace) {
            super(id, model, preset, new NbtCompound().putDouble("x", pos.getX() + 0.5).putDouble("y", pos.getY())
                .putDouble("z", pos.getZ() + 0.5), Integer.MAX_VALUE, "");
            this.pos = pos;
            this.chunk = chunk;
            original = chunk.getBlockState(pos);
            mask = replace ? new BlockMeshMask(chunk, pos, original) : null;
        }

        boolean valid() {
            val level = Minecraft.getInstance().level;
            if (level == null || level != chunk.getLevel() || loaded(level, pos) != chunk) return false;
            val current = chunk.getBlockState(pos);
            return mask == null ? current.is(original.getBlock()) : current == original;
        }

        @Override void close() {
            if (mask != null) mask.publish(false);
            super.close();
        }
    }

    // Named scenes, scoped scenes, entity substitutions, and blocks use separate key types.
    private final @NonNull Map<Object, Instance> instances = new LinkedHashMap<>();
    private final PendingEntityModels pendingModels = new PendingEntityModels();
    private final PoseHold holds = new PoseHold();

    public boolean hold(String id,UUID entity,int milliseconds) {
        return holds.request(id,entity,milliseconds);
    }
    public JsonObject holdState() { return holds.describe(); }
    public final @NonNull ItemModels items = new ItemModels();

    public void loadWeaponAnimations(@Nullable NbtCompound animations) {
        loadWeaponAnimations(animations, null);
    }

    public void loadWeaponAnimations(@Nullable NbtCompound animations, @Nullable NbtCompound actions) {
        weaponAnimations.load(animations);
        weaponActions.load(actions);
    }

    public void describeAssets(@NonNull JsonObject data) {
        data.addProperty("blockbench-atlases", BlockbenchAtlas.count());
        data.addProperty("blockbench-pixels", BlockbenchAtlas.pixels());
        data.addProperty("blockbench-pbr", PbrTexture.available());
        data.addProperty("blockbench-pbr-loads", PbrTexture.loads());
        data.addProperty("blockbench-pbr-failures", PbrTexture.failures());
        data.addProperty("entity-models", entityModels.size());
        data.addProperty("scene-sounds", SceneSound.managed);
        BedrockParticles.describeTextures(data);
    }

    private final WeaponActions weaponActions = new WeaponActions();
    final @NonNull WeaponAnimations weaponAnimations = new WeaponAnimations();
    private final @NonNull EffectFactories factories = new EffectFactories(BedrockModel::new, BedrockParticles::new, WorldSprite::new);
    private final @NonNull EffectAssets<Registration, EffectAsset> assets = new EffectAssets<>(factories::isCurrent);
    private boolean shutdown;
    final @NonNull EntityModelSelector entityModels = new EntityModelSelector();
    private final @NonNull BlockModelIndex<LevelChunk> blockModels = new BlockModelIndex<>();
    private @NonNull NbtCompound catalog = new NbtCompound();

    public void register(@NonNull String type, @NonNull EffectAsset.Factory factory) {
        factories.register(type, factory);
    }

    public @NonNull Runnable register(@NonNull String type, @NonNull EffectAsset.Factory factory,
                               @NonNull Consumer<? super EffectAsset> onRelease) {
        return factories.register(type, factory, onRelease);
    }

    private void retire() {
        if (!factories.takeRetired()) return;
        assets.retire();
        instances.values().removeIf(instance -> {
            if (instance.closeRetired()) return true;
            instance.children.removeIf(Instance::closeRetired);
            return false;
        });
    }

    public void afterFrame() {
        retire();
        assets.afterFrame();
    }

    public void shutdown() {
        shutdown = true;
        clear();
        assets.afterFrame();
    }

    public void clear() {
        stop("*");
        blockModels.resetSequences();
        items.clear();
        loadWeaponAnimations(null, null);
        assets.clear();
        catalog = new NbtCompound();
        entityModels.load(null, null);
        // ClientEffects is still resetting the session. Call extensions only at the next safe point.
    }

    public void loadEntityModels(@NonNull NbtCompound presets, @Nullable NbtCompound rules, @Nullable NbtCompound conditions) {
        pendingModels.clear();
        catalog = presets;
        entityModels.load(rules, conditions);
    }

    public boolean stop(@NonNull String id, @NonNull UUID instance) {
        var removed = instances.remove(new SceneBinding(id, instance, true));
        if (removed == null) return false;
        removed.close();
        return true;
    }

    public void stop(@NonNull String id) {
        holds.clear(id);
        if ("*".equals(id)) {
            blockModels.stop();
            pendingModels.clear();
            instances.values().forEach(Instance::close);
            instances.clear();
        } else {
            val removed = instances.remove(id);
            if (removed != null) removed.close();
            instances.entrySet().removeIf(entry -> {
                if (!(entry.getKey() instanceof SceneBinding binding) || !binding.id().equals(id)) return false;
                entry.getValue().close();
                return true;
            });
        }
    }

    public boolean animate(@NonNull String id, @NonNull String name) {
        boolean found = animate(instances.get(id), name);
        for (val key : List.copyOf(instances.keySet())) {
            if (key instanceof SceneBinding binding && binding.id().equals(id)) found |= animate(instances.get(key), name);
        }
        return found;
    }

    public boolean weaponAction(@NonNull NbtCompound request) {
        val action = WeaponActionCommand.parse(request);
        val level = Minecraft.getInstance().level;
        if (action == null || level == null || !(instances.get(action.target()) instanceof LivingModel actor)) return false;
        val entity = pers.neige.engine.client.platform.ClientAccess.entity(level, action.target());
        return entity instanceof LivingEntity living && living.getId() == actor.entityId
            && actor.weaponAction(action, living, weaponActions);
    }

    private boolean animate(@Nullable Instance instance, @NonNull String name) {
        if (instance == null || instance.asset == null) return false;
        boolean automatic = name.isEmpty() && instance.states != null;
        instance.animate(automatic ? instance.preset.getString("clip", "") : name);
        instance.automatic = automatic;
        if (instance instanceof LivingModel actor) actor.manualClip(!name.isEmpty());
        start(instance);
        return true;
    }

    public boolean block(@NonNull NbtCompound presets, @NonNull String command) throws IOException {
        val parsed = BlockModelCommand.parse(command);
        if (parsed == null) return false;
        val pos = new BlockPos(parsed.x(), parsed.y(), parsed.z());
        if (parsed.id().equals("restore") && instances.get(pos) instanceof BlockInstance block
            && block.selected != null) return true;
        val previous = instances.remove(pos);
        if (previous != null) previous.close();
        if (blockModels.active()) blockModels.changed();
        if (parsed.id().equals("restore")) return true;
        val level = Minecraft.getInstance().level;
        if (level == null || !level.isInWorldBounds(pos)) return false;
        val chunk = loaded(level, pos);
        if (chunk == null) return false;
        val state = chunk.getBlockState(pos);
        if (parsed.replace() && (state.getRenderShape() != RenderShape.MODEL || state.hasBlockEntity()
            || !state.getFluidState().isEmpty())) return false;
        return showBlock(presets, parsed.id(), pos, chunk, parsed.replace(), null);
    }

    private boolean showBlock(@NonNull NbtCompound presets, @NonNull String id, @NonNull BlockPos pos,
                              @NonNull LevelChunk chunk, boolean replace,
                              @Nullable BlockModelIndex.Match<LevelChunk> selected) throws IOException {
        val preset = presets.getCompound(id);
        if (preset == null || selected != null && !"model".equals(preset.getString("type", ""))
            || !(resolve(id, preset) instanceof BedrockModel model)
            || !model.available()
            || (selected == null ? !makeRoom() : instances.size() >= BlockModelIndex.MAX_INSTANCES)) return false;
        catalog = presets;
        val instance = new BlockInstance(id, model, preset, pos, chunk, replace);
        instance.owner = assets.retain(model);
        instance.selected = selected;
        start(instance);
        if (instance.mask != null) instance.mask.publish(true);
        instances.put(pos, instance);
        return true;
    }

    public void snapshot(@NonNull NbtCompound data) {
        val level = Minecraft.getInstance().level;
        if (level == null) return;
        val packet = BlockModelSnapshot.read(data, level.dimension().identifier().toString());
        if (packet == null) return;
        for (val entry : packet.entries()) {
            if (!level.isInWorldBounds(new BlockPos(entry.x(), entry.y(), entry.z()))) return;
        }
        val chunk = level.getChunkSource().getChunk(packet.chunkX(), packet.chunkZ(), ChunkStatus.FULL, false);
        blockModels.accept(packet, chunk);
    }

    public void unloadChunk(@NonNull LevelChunk chunk) {
        if (instances.isEmpty() && !blockModels.active()) return;
        val pos = chunk.getPos();
        blockModels.unload(chunk.getLevel().dimension().identifier().toString(), pos.x(), pos.z(), chunk);
        instances.values().removeIf(value -> {
            if (!(value instanceof BlockInstance block) || block.chunk != chunk) return false;
            block.close();
            return true;
        });
    }

    private @NonNull String selectBlocks() {
        if (!blockModels.active()) return "";
        val mc = Minecraft.getInstance();
        val level = mc.level;
        val player = mc.player;
        if (level == null || player == null) return "";
        blockModels.checkOwners(chunk -> chunk.getLevel() == level && level.getChunkSource().getChunk(
            chunk.getPos().x(), chunk.getPos().z(), ChunkStatus.FULL, false) == chunk);
        val center = player.blockPosition();
        val cursor = new BlockPos.MutableBlockPos();
        val selection = blockModels.select(slots(false), center.getX(), center.getY(), center.getZ(), (chunk, entry) -> {
            cursor.set(entry.x(), entry.y(), entry.z());
            if (chunk.getLevel() != level || loaded(level, cursor) != chunk) return false;
            if (instances.get(cursor) instanceof BlockInstance block && block.selected == null) return false;
            if (chunk.getBlockState(cursor).is(Blocks.STONE)) return true;
            blockModels.awaitStone();
            return false;
        });
        if (selection == null) return "";
        val winners = new LinkedHashMap<BlockPos, BlockModelIndex.Match<LevelChunk>>();
        for (val match : selection) {
            val entry = match.entry();
            winners.put(new BlockPos(entry.x(), entry.y(), entry.z()), match);
        }
        instances.values().removeIf(value -> {
            if (!(value instanceof BlockInstance block) || block.selected == null) return false;
            val match = winners.get(block.pos);
            if (match != null && block.selected.sameDisplay(match)) {
                block.selected = match;
                winners.remove(block.pos);
                return false;
            }
            block.close();
            return true;
        });
        var error = "";
        for (val pending : winners.entrySet()) {
            val match = pending.getValue();
            val entry = match.entry();
            try {
                if (!showBlock(catalog, entry.model(), pending.getKey(), match.owner(), entry.replace(), match)) {
                    throw new IllegalArgumentException("Missing block model");
                }
            } catch (IOException | RuntimeException failure) {
                blockModels.reject(entry);
                error = "block-model-snapshot:" + entry.model() + ":" + failure.getClass().getSimpleName();
            }
        }
        return error;
    }

    public boolean blockAnimation(@NonNull NbtCompound request) {
        val level = Minecraft.getInstance().level;
        if (level == null) return false;
        val command = BlockAnimationCommand.read(request, level.dimension().identifier().toString());
        if (command == null) return false;
        val pos = new BlockPos(command.x(), command.y(), command.z());
        if (!(instances.get(pos) instanceof BlockInstance block) || !block.valid()
            || !(block.asset instanceof BedrockModel model)) return false;
        val name = command.clipOrDefault(block.preset);
        val next = block.resolveClip(name);
        val from = block.captureBlend();

        // Resolve tick zero against the candidate pose. The live model owns the mask throughout the switch.
        if (next == null || next.cues().isEmpty()) {
            block.applyClip(name, next, from);
            return true;
        }
        val pending = new ArrayList<Instance>();
        try {
            val anchor = block.origin.add(block.offset);
            val blend = from == null ? null : new BoneBlend(from, 0);
            block.snapshot(null, 0);
            val pose = block.eventPose(next, name, 0, blend);
            next.events(-1, 0, cue -> {
                if (!canAttach(block, cue, pending.size())) return;
                val child = attachment(block, cue);
                if (child == null) throw new IllegalArgumentException("Unavailable block animation event");
                pending.add(child);
                if (unbound(cue)) {
                    val transform = child.locator.isEmpty() ? null : model.locator(child.locator, pose);
                    detach(child, anchor, transform);
                }
            });
            for (val child : pending) {
                if (child.sound == null) continue;
                followSound(child, anchor, child.locator.isEmpty() ? null : model.locator(child.locator, pose));
            }
        } catch (RuntimeException failure) {
            pending.forEach(Instance::close);
            throw failure;
        }
        block.applyClip(name, next, from);
        block.children.addAll(pending);
        block.eventCount += pending.size();
        return true;
    }

    public boolean model(@NonNull NbtCompound presets, @NonNull NbtCompound request) throws IOException {
        val target = UUID.fromString(request.getString("target", ""));
        val parts = request.getString("command", "").trim().split("\\s+");
        if ("restore".equals(parts[0]) || "set".equals(parts[0])) {
            pendingModels.cancel(target);
            val previous = instances.remove(target);
            if (previous != null) previous.close();
            if ("restore".equals(parts[0])) return true;
            val level = Minecraft.getInstance().level;
            if (level == null || parts.length != 2) return false;
            val preset = presets.getCompound(parts[1]);
            if (preset == null || !"model".equals(preset.getString("type", ""))) return false;
            val found = pers.neige.engine.client.platform.ClientAccess.entity(level, target);
            if (found == null) {
                if (presets != catalog) return false;
                return pendingModels.waitFor(level, target, parts[1]);
            }
            if (!(found instanceof LivingEntity entity) || !entity.isAlive()) return false;
            if (!(resolve(parts[1], preset) instanceof BedrockModel model)) return false;
            if (!makeRoom()) throw new IllegalStateException("Model limit");
            catalog = presets;
            val actor = new LivingModel(parts[1], model, preset, request, entity);
            actor.owner = assets.retain(model);
            start(actor);
            instances.put(target, actor);
            return true;
        }
        if (!(instances.get(target) instanceof LivingModel actor)) return false;
        switch (parts[0]) {
            case "animate" -> { return animate(actor, parts.length > 1 ? parts[1] : ""); }
            case "emote", "flight" -> {
                if (!PlayerControlCommand.valid(parts)) return false;
                if ("flight".equals(parts[0])) return actor.flight("1".equals(parts[1]), "1".equals(parts[2]));
                return actor.emote(parts.length > 1 ? parts[1] : PlayerControllers.STOP);
            }
            case "hide", "show" -> actor.visible(parts[1], "show".equals(parts[0]));
            case "layer" -> actor.layer(parts.length > 1 ? parts[1] : "", parts.length > 2 ? parts[2] : "");
            case "layer-set", "layer-clear" -> {
                val change = LayerCommand.parse(parts);
                if (change == null) return false;
                actor.changeLayer(change);
            }
            default -> { return false; }
        }
        return true;
    }

    /** Explicit commands precede automatic mobs, which in turn precede automatic blocks. */
    private boolean makeRoom() {
        if (instances.size() < BlockModelIndex.MAX_INSTANCES) return true;
        LivingModel last = null;
        BlockInstance farthest = null;
        for (val value : instances.values()) {
            if (value instanceof BlockInstance block && block.selected != null
                && (farthest == null || block.selected.compareTo(farthest.selected) > 0)) farthest = block;
            if (value instanceof LivingModel actor && actor.selected != null
                && (last == null || actor.selected.compareTo(last.selected) > 0)) last = actor;
        }
        if (farthest != null) {
            instances.remove(farthest.pos);
            farthest.close();
            blockModels.changed();
            return true;
        }
        if (last == null) return false;
        instances.remove(last.target);
        last.close();
        return true;
    }

    private int slots(boolean living) {
        int mobs = 0, blocks = 0;
        for (val value : instances.values()) {
            if (value instanceof BlockInstance block && block.selected != null) blocks++;
            if (value instanceof LivingModel actor && actor.selected != null) mobs++;
        }
        return BlockModelIndex.available(living, instances.size(), mobs, blocks);
    }

    private @NonNull String selectModels() {
        val mc = Minecraft.getInstance();
        val level = mc.level;
        val player = mc.player;
        int slots = slots(true);
        val selection = entityModels.new Selection(slots);
        if (slots > 0 && level != null && player != null && player.isAlive()) {
            // Visit the loaded sections without collecting an unbounded list of nearby mobs.
            level.getEntities(EntityTypeTest.<Entity, Mob>forClass(Mob.class),
                player.getBoundingBox().inflate(EntityModelSelector.RANGE), mob -> {
                    if (mob.isRemoved() || !LivingModel.visible(mob)) return false;
                    val distance = mob.distanceToSqr(player);
                    if (!selection.competitive(mob.getId(), distance)) return false;
                    if (instances.get(mob.getUUID()) instanceof LivingModel actor && actor.selected == null) return false;
                    selection.offer(mob.getUUID(), mob.getId(), distance, ClientEntityView.of(mob));
                    return false;
                }, List.of());
        }
        val winners = selection.winners();
        instances.values().removeIf(value -> {
            if (!(value instanceof LivingModel actor) || actor.selected == null) return false;
            val winner = winners.get(actor.target);
            if (winner != null && winner.entityId() == actor.entityId && actor.id.equals(winner.rule().model())) {
                actor.selected = winner;
                return false;
            }
            actor.close();
            return true;
        });
        var error = "";
        for (val match : winners.values()) {
            val id = match.rule().model();
            if (instances.containsKey(match.target()) || entityModels.failed(id)) continue;
            if (!(pers.neige.engine.client.platform.ClientAccess.entity(level, match.target()) instanceof Mob mob) || mob.getId() != match.entityId()) continue;
            try {
                val preset = catalog.getCompound(id);
                if (preset == null || !"model".equals(preset.getString("type", ""))
                    || !(resolve(id, preset) instanceof BedrockModel model)) throw new IllegalArgumentException("Missing model");
                val request = new NbtCompound().putString("target", match.target().toString());
                val actor = new LivingModel(id, model, preset, request, mob);
                actor.selected = match;
                if (!makeRoom()) break;
                actor.owner = assets.retain(model);
                start(actor);
                instances.put(match.target(), actor);
            } catch (IOException | RuntimeException failure) {
                entityModels.reject(id);
                error = "entity-model:" + id + ":" + failure.getClass().getSimpleName();
            }
        }
        return error;
    }

    public boolean hasLivingModels() { return !instances.isEmpty() || items.hasViews() || holds.active(); }

    @Nullable LivingModel firstPerson(LivingEntity player) {
        if (instances.get(player.getUUID()) instanceof LivingModel actor && actor.entityId == player.getId()
            && actor.asset instanceof BedrockModel model && model.hasArms() && LivingModel.visible(player)) return actor;
        return null;
    }

    public void extractLiving(@NonNull LivingEntity entity, @NonNull net.minecraft.client.renderer.entity.state.LivingEntityRenderState state) {
        float delta = state.partialTick;
        val bound = instances.get(entity.getUUID());
        holds.extract(entity, state, bound instanceof LivingModel model ? model : null);
        if (bound instanceof LivingModel actor) actor.extract(entity, state, delta, items);
        EquipmentFrame.extract(items, entity, state);
        if (entity.getVehicle() instanceof LivingEntity mount && instances.get(mount.getUUID()) instanceof LivingModel actor) {
            actor.seat(mount, entity, state, delta);
        }
    }

    public @Nullable EffectAsset resolve(@NonNull String id, @NonNull NbtCompound preset) throws IOException {
        if (shutdown) throw new IllegalStateException("Effect renderer stopped");
        if ("sound".equals(preset.getString("type", ""))) return null;
        var asset = assets.get(id);
        if (asset == null) {
            val registration = factories.get(preset.getString("type", ""));
            if (registration == null) throw new IllegalArgumentException("Unknown effect");
            asset = registration.factory().load(preset);
            if (asset instanceof BedrockParticles) {
                assets.removeIf(old -> old instanceof BedrockParticles particles && !particles.used());
            }
            if (asset instanceof BedrockModel model && model.atlas() != null) {
                assets.put(id, registration, asset, ignored -> model.atlas().release());
            } else assets.put(id, registration, asset, registration.onRelease());
        }
        return asset;
    }

    public void play(@NonNull String id, @NonNull NbtCompound catalog, @NonNull NbtCompound request,
              int duration) throws IOException {
        if (shutdown) throw new IllegalStateException("Effect renderer stopped");
        val preset = catalog.getCompound(id);
        var placed = request.contains("instance") ? ScenePlacement.read(request) : null;
        boolean scoped = placed != null || preset.getBoolean("per-target", false);
        if (placed != null && factories.get(preset.getString("type", "")) == null)
            throw new IllegalArgumentException("Not a world asset");
        Object key = placed == null ? SceneBinding.key(id, scoped && request.contains("target")
            ? UUID.fromString(request.getString("target", "")) : null, scoped) : new SceneBinding(id, placed.instance(), true);
        if (!instances.containsKey(key)) {
            long count = instances.keySet().stream().filter(key.getClass()::isInstance).count();
            if (count >= (scoped ? SceneBinding.LIMIT : 16) || !makeRoom()) throw new IllegalStateException("Instance limit");
        }
        this.catalog = catalog;
        val instance = switch (preset.getString("type", "")) {
            case "trail" -> new EntityTrail(id, preset, request, duration,
                target -> instances.get(target) instanceof LivingModel actor ? actor : null);
            case "shockwave" -> new BlockWave(id, preset, request, duration);
            case "gif" -> new WorldGif(id, preset, request, duration);
            default -> instance(id, preset, request, duration, "");
        };
        start(instance);
        val previous = instances.put(key, instance);
        if (previous != null) previous.close();
    }

    private @NonNull Instance instance(@NonNull String id, @NonNull NbtCompound preset, @NonNull NbtCompound request,
                                       int duration, @NonNull String locator) throws IOException {
        val asset = resolve(id, preset);
        val instance = new Instance(id, asset, preset, request, duration, locator);
        instance.owner = assets.retain(asset);
        return instance;
    }

    private void start(@NonNull Instance instance) {
        try {
            advance(instance, -1);
        } catch (RuntimeException failure) {
            val key = instance instanceof BlockInstance block ? block.pos
                : instance instanceof LivingModel ? instance.target : instance.binding();
            instances.remove(key, instance);
            instance.close();
            throw failure;
        }
    }

    public @NonNull String refresh() {
        retire();
        assets.clear();
        entityModels.refresh();
        blockModels.refresh();
        BedrockParticles.invalidateTextures();
        var error = "";
        val iterator = instances.values().iterator();
        while (iterator.hasNext()) {
            val instance = iterator.next();
            try {
                if (instance instanceof LivingModel actor && actor.selected != null && entityModels.failed(actor.id)) {
                    instance.close();
                    iterator.remove();
                    continue;
                }
                if (instance instanceof WorldMotion motion) {
                    motion.refresh();
                    continue;
                }
                // Resolve and validate the entire group before replacing any live resource.
                val changes = new ArrayList<Runnable>();
                if (instance instanceof LivingModel actor) actor.resetWeapon();
                prepareRefresh(instance, changes);
                for (val child : instance.children) prepareRefresh(child, changes);
                changes.forEach(Runnable::run);
                if (instance instanceof LivingModel actor) actor.validate((BedrockModel) instance.asset);
            } catch (RuntimeException | IOException failure) {
                if (instance instanceof BlockInstance block && block.selected != null) blockModels.reject(block.selected.entry());
                if (instance instanceof LivingModel actor && actor.selected != null) entityModels.reject(actor.id);
                if (instance instanceof LivingModel || instance instanceof BlockInstance || instance instanceof WorldMotion
                    || instance.asset instanceof BedrockParticles
                    || instance.children.stream().anyMatch(child -> child.asset instanceof BedrockParticles)) {
                    instance.close();
                    iterator.remove();
                }
                error = "reload:" + instance.id + ":" + failure.getClass().getSimpleName();
            }
        }
        return error;
    }

    private void prepareRefresh(@NonNull Instance instance, @NonNull List<Runnable> changes) throws IOException {
        if (instance.sound != null) {
            if (instance.preset.getBoolean("loop", false)) {
                val next = new SceneSound(instance.preset);
                changes.add(() -> {
                    instance.sound.close();
                    instance.sound = next;
                });
            }
            return;
        }
        if (instance.owner != null && instance.owner.retired()) throw new IllegalStateException("Effect factory retired");
        val asset = resolve(instance.id, instance.preset);
        if (instance.owner != null && instance.owner.retired()) throw new IllegalStateException("Effect factory retired");
        if (instance instanceof BlockInstance && (!(asset instanceof BedrockModel model) || !model.available())) {
            throw new IllegalArgumentException("Missing block model");
        }
        val clip = asset.clip(instance.clipName);
        if (clip == null && !instance.clipName.isEmpty()) throw new IllegalArgumentException("Missing clip");
        if (clip != null && instance.playbackRate != 1f && !clip.cues().isEmpty()) {
            throw new IllegalArgumentException("Cannot retime a replacement with events");
        }
        for (val child : instance.children) {
            if (child.detached != null || child.locator.isEmpty()) continue;
            if (!(asset instanceof BedrockModel model) || clip == null) throw new IllegalArgumentException("Missing model");
            model.checkLocator(child.locator);
        }
        changes.add(() -> {
            if (instance.owner != null) instance.owner.drop();
            instance.owner = assets.retain(asset);
            if (instance.asset instanceof BedrockParticles previous) previous.release();
            if (asset instanceof BedrockParticles particles) {
                particles.retain();
                instance.simulation = null;
                instance.clipStart = instance.age;
            }
            instance.asset = asset;
            instance.clip = clip;
            instance.variables = null;
            instance.query = null;
            instance.metrics = new Metrics();
        });
    }

    private void advance(@NonNull Instance value, int previous) {
        if (value.outgoing != null && value.age - value.clipStart >= value.blendTicks) value.outgoing = null;
        val level = Minecraft.getInstance().level;
        val entity = value.target == null || level == null ? null : pers.neige.engine.client.platform.ClientAccess.entity(level, value.target);
        value.sampleStates(entity);
        value.snapshot(entity, 0);
        val attack = entity instanceof LivingEntity living && value.attacking(living);
        if (value instanceof LivingModel actor && entity instanceof LivingEntity living) {
            actor.prepareWeapons(living, attack, weaponAnimations);
        }
        if (entity != null && value.automatic) {
            val name = value.stateClip(entity, attack);
            if (!value.requestedClip.equals(name)) {
                value.animate(name);
                previous = -1;
            }
        }
        boolean ageBase = previous >= 0;
        if (!value.children.isEmpty()) value.children.removeIf(child -> {
            if (!ageBase && child.scope == Scope.BASE) return false;
            if (++child.age < child.duration) return false;
            child.close();
            return true;
        });
        if (value instanceof LivingModel actor && entity instanceof LivingEntity living) {
            actor.advanceLayers(living, attack, cue -> attach(value, cue, entity));
            if (weaponActions.has(actor.id)) {
                actor.advanceWeapon(living, attack, weaponActions,
                    trail -> trail(actor, trail, actor.target, Scope.WEAPON), cue -> weaponCue(actor, cue, living));
                if (!actor.shots.isEmpty()) actor.shots.removeIf(shot -> {
                    if (level == null || actor.age >= shot.deadline()) return true;
                    val projectile = pers.neige.engine.client.platform.ClientAccess.entity(level, shot.target());
                    if (projectile == null) return false;
                    if (projectile instanceof net.minecraft.world.entity.projectile.Projectile) {
                        trail(actor, shot.trail(), shot.target(), Scope.PROJECTILE);
                    }
                    return true;
                });
                actor.children.removeIf(child -> {
                    if (!(child instanceof EntityTrail trail) || child.age == 0 || trail.update()) return false;
                    child.close();
                    return true;
                });
            }
        }
        if (value.clip != null && !value.clip.cues().isEmpty()) {
            value.clip.events(previous, value.age - value.clipStart, cue -> attach(value, cue, entity));
        }
        if (value.sound == null && value.children.isEmpty()) return;
        if (value.target != null && entity == null) {
            if (value.sound != null) value.sound.close();
            for (val child : value.children) if (child.sound != null) child.sound.close();
            return;
        }
        follow(value, entity);
    }

    private void weaponCue(LivingModel actor, AnimationClip.Cue cue, LivingEntity living) {
        int before = actor.children.size();
        try {
            attach(actor, cue, living);
            if (actor.children.size() > before) {
                actor.children.get(before).scope = Scope.WEAPON;
                actor.weapon.events++;
            }
        } catch (RuntimeException invalid) {
            // An optional missing resource must not remove the actor or its unrelated attachments.
        }
    }

    private void trail(LivingModel actor, String id, UUID target, Scope scope) {
        val preset = catalog.getCompound(id);
        if (preset == null || !"trail".equals(preset.getString("type", ""))
            || preset.contains("locator") != (scope == Scope.WEAPON)
            || !canAttach(actor, "trail", actor.children.size())) return;
        try {
            val request = new NbtCompound().putString("target", target.toString());
            val trail = new EntityTrail(id, preset, request, Math.clamp(preset.getInt("duration-ticks", 60), 1, 1200),
                uuid -> instances.get(uuid) instanceof LivingModel model ? model : null);
            trail.scope = scope;
            actor.children.add(trail);
        } catch (IOException | RuntimeException unavailable) {
            // A missing texture, hidden locator or despawned projectile only skips its own trail.
        }
    }

    private static boolean unbound(@NonNull AnimationClip.Cue cue) {
        return !cue.bindToActor() && "particle".equals(cue.type());
    }

    private static void detach(@NonNull Instance child, @NonNull Vec3 anchor, @Nullable Matrix4f transform) {
        val pos = anchor.add(child.offset);
        child.detached = ParticleAnchor.capture(pos.x, pos.y, pos.z, transform);
    }

    private void attach(@NonNull Instance value, @NonNull AnimationClip.Cue cue, @Nullable Entity entity) {
        // A target that has not spawned yet has no world position. Never use the view fallback.
        if (unbound(cue) && value.target != null && entity == null) return;
        if (!canAttach(value, cue, value.children.size())) return;
        val child = attachment(value, cue);
        if (child == null) return;
        if (unbound(cue)) {
            try {
                // Sample a standalone clip at the actual cue, even for multiple cues in a single tick.
                // A living model needs its current layers, hidden bones and body rotation.
                val transform = !child.locator.isEmpty() && !(value instanceof LivingModel)
                    && value.asset instanceof BedrockModel model && value.clip != null
                    ? model.locator(child.locator, value.eventPose(value.clip, value.clipName,
                        cue.micros() / 1000000f, value.blend(0)))
                    : value.transform(child.locator, 0);
                if (transform == null && !child.locator.isEmpty()) {
                    child.close();
                    return;
                }
                double cueTick = value.clipStart + cue.micros() / 50000.0;
                var at = value.travel(anchor(value, entity), Math.clamp(cueTick - value.age, -1, 0));
                detach(child, at, value.orient(transform, value.rotation(entity, 0), false));
            } catch (RuntimeException failure) {
                child.close();
                throw failure;
            }
        }
        value.children.add(child);
        value.eventCount++;
    }

    private boolean canAttach(@NonNull Instance value, @NonNull AnimationClip.Cue cue, int attached) {
        return canAttach(value, cue.type(), attached);
    }

    private boolean canAttach(Instance value, String type, int attached) {
        val limits = BedrockEventLimits.CLIENT;
        if (attached >= limits.perModel()) return false;
        int active = attached;
        for (val root : instances.values()) if (root != value) active += root.children.size();
        return limits.accepts(type, attached, active);
    }

    private @Nullable Instance attachment(@NonNull Instance value, @NonNull AnimationClip.Cue cue) {
        val data = catalog.getCompound(cue.effect());
        if (data == null || !cue.type().equals(data.getString("type", ""))) return null;
        try {
            if (!cue.locator().isEmpty() && !(value.asset instanceof BedrockModel)) return null;
            if (!cue.type().equals("sound") && factories.get(cue.type()) == null) return null;
            return instance(cue.effect(), data, new NbtCompound(),
                Math.clamp(data.getInt("duration-ticks", 60), 1, 72000), cue.locator());
        } catch (IOException failure) {
            throw new java.io.UncheckedIOException(failure);
        }
    }

    private static @NonNull Vec3 anchor(@NonNull Instance value, @Nullable Entity entity) {
        val offset = value instanceof LivingModel actor && entity instanceof LivingEntity living
            ? actor.rotatedOffset(living, 0) : value.offset;
        return value.travel((entity == null ? value.origin : entity.position()).add(offset), value.age);
    }

    private void follow(@NonNull Instance value, @Nullable Entity entity) {
        val anchor = anchor(value, entity);
        if (value.sound != null) value.sound.follow(anchor);
        for (val child : value.children) {
            if (child.sound == null) continue;
            try {
                followSound(child, anchor, value.transform(child.locator, 0));
            } catch (IllegalArgumentException missing) {
                if (child.scope != Scope.WEAPON) throw missing;
                child.sound.close();
            }
        }
    }

    private static void followSound(@NonNull Instance child, @NonNull Vec3 anchor, @Nullable Matrix4f transform) {
        if (transform == null && !child.locator.isEmpty()) {
            child.sound.close();
            return;
        }
        val source = located(anchor, transform).add(child.offset);
        child.metrics.lastPosition = source;
        child.sound.follow(source);
    }

    private static @NonNull Vec3 located(@NonNull Vec3 pos, @Nullable Matrix4f transform) {
        return transform == null ? pos : pos.add(transform.m30(), transform.m31(), transform.m32());
    }

    public @NonNull String tick() {
        holds.tick();
        retire();
        var error = selectBlocks();
        if (pendingModels.size() > 0) {
            val level = Minecraft.getInstance().level;
            val bindError = new String[1];
            pendingModels.tick(level, id -> level != null && pers.neige.engine.client.platform.ClientAccess.entity(level, id) != null,
                (id, preset) -> {
                    try {
                        val data = new NbtCompound().putString("target", id.toString()).putString("command", "set " + preset);
                        model(catalog, data);
                    } catch (IOException | RuntimeException failure) {
                        bindError[0] = "entity-model:" + preset + ":" + failure.getClass().getSimpleName();
                    }
                });
            if (bindError[0] != null) error = bindError[0];
        }
        val iterator = instances.values().iterator();
        while (iterator.hasNext()) {
            val value = iterator.next();
            try {
                if (value instanceof BlockInstance block && !block.valid()) {
                    if (blockModels.active()) blockModels.changed();
                    value.close();
                    iterator.remove();
                    continue;
                }
                if ((value.asset instanceof BedrockParticles || value.scoped) && value.target != null && !(value instanceof LivingModel)) {
                    if (value.scoped && value.asset instanceof BedrockModel) {
                        var required = value.preset.getString("linked-clip", "");
                        if (!required.isEmpty()) {
                            var playing = instances.get(value.target) instanceof LivingModel source ? source.clipName : "";
                            if (SceneBinding.interrupted(required, playing, value.age,
                                    value.preset.getInt("commit-tick", 0), value.linked)) {
                                value.close();
                                iterator.remove();
                                continue;
                            }
                            value.linked |= required.equals(playing);
                        }
                    }
                    val level = Minecraft.getInstance().level;
                    val entity = level == null ? null : pers.neige.engine.client.platform.ClientAccess.entity(level, value.target);
                    // A custom payload may precede the vanilla spawn packet.
                    if (entity == null ? value.age >= 20 || value.metrics.frames > 0
                        : !entity.isAlive() || entity.isInvisible() || entity.isSpectator()) {
                        value.close();
                        iterator.remove();
                        continue;
                    }
                }
                if (value instanceof LivingModel actor) {
                    val level = Minecraft.getInstance().level;
                    if (level == null || !(pers.neige.engine.client.platform.ClientAccess.entity(level, value.target) instanceof LivingEntity living)
                        || living.getId() != actor.entityId || !living.isAlive()) {
                        actor.close();
                        iterator.remove();
                        continue;
                    }
                    if (!LivingModel.visible(living)) {
                        actor.invisibleTicks++;
                        actor.close();
                        if (actor.selected != null) iterator.remove();
                        continue;
                    }
                }
                if (value instanceof LivingModel actor && holds.skip(actor)) continue;
                if (++value.age < value.duration) {
                    if (value instanceof WorldMotion motion) {
                        if (motion.update()) continue;
                    } else {
                        advance(value, value.age - value.clipStart - 1);
                        continue;
                    }
                }
            } catch (RuntimeException failure) {
                if (value instanceof BlockInstance block && block.selected != null) blockModels.reject(block.selected.entry());
                if (value instanceof LivingModel actor && actor.selected != null) entityModels.reject(actor.id);
                error = "tick:" + value.id + ":" + failure.getClass().getSimpleName();
            }
            value.close();
            iterator.remove();
        }
        if (entityModels.due()) {
            val failure = selectModels();
            if (!failure.isEmpty()) error = failure;
        }
        assets.drain();
        return error;
    }

    public void extract(@NonNull ExtractLevelRenderStateEvent event) {
        retire();
        if (instances.isEmpty()) return;
        assets.extracting();
        val frames = new ArrayList<Frame>(instances.size());
        val motions = new ArrayList<WorldMotion.Draw>();
        int[] collisionBudget = {512};
        float delta = event.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        for (val value : instances.values()) {
            if (value instanceof WorldMotion motion) {
                val snapshot = motion.extract(event.getCamera().position(), delta);
                if (snapshot != null) motions.add(snapshot);
                continue;
            }
            if (value.asset == null) continue;
            var pos = value.origin;
            var offset = value.offset;
            float yaw = value.lastYaw = value.rotation(null, delta);
            if (value.target != null) {
                val entity = pers.neige.engine.client.platform.ClientAccess.entity(event.getLevel(), value.target);
                if (entity == null) continue;
                if ((value.asset instanceof BedrockParticles || value.scoped) && (!entity.isAlive() || entity.isInvisible() || entity.isSpectator())) continue;
                val mc = Minecraft.getInstance();
                value.hiddenInView = SceneBinding.hidden(value.showFirstPerson, mc.options.getCameraType().isFirstPerson(), entity == mc.getCameraEntity());
                if (value.hiddenInView) continue;
                yaw = value.lastYaw = value.rotation(entity, delta);
                if (value instanceof LivingModel && (!(entity instanceof LivingEntity living)
                    || !LivingModel.visible(living) || value.children.isEmpty())) continue;
                pos = entity.getPosition(delta);
                value.snapshot(entity, delta);
                if (value instanceof LivingModel actor && entity instanceof LivingEntity living) {
                    offset = actor.rotatedOffset(living, delta);
                }
            }
            if (value.target == null) value.snapshot(null, delta);
            pos = value.travel(pos.add(offset), value.age + delta);
            // A masked block must keep a visual representation until the chunk unloads.
            val visible = pos.distanceToSqr(event.getCamera().position()) <= value.renderRange * value.renderRange
                || value instanceof BlockInstance block && block.mask != null;
            if (visible && !(value instanceof LivingModel)) {
                frames.add(frame(value, event, delta, pos, value.orient(null, yaw, true), collisionBudget));
            }
            for (val child : value.children) {
                if (child instanceof EntityTrail trail) {
                    val snapshot = trail.extract(event.getCamera().position(), delta);
                    if (snapshot != null) motions.add(snapshot);
                    continue;
                }
                if (child.asset == null) continue;
                val spawn = child.detached;
                if (spawn != null) {
                    val fixed = new Vec3(spawn.x(), spawn.y(), spawn.z());
                    if (fixed.distanceToSqr(event.getCamera().position()) <= value.renderRange * value.renderRange) {
                        frames.add(frame(child, event, delta, fixed, spawn.orientation(), collisionBudget));
                    }
                    continue;
                }
                if (!visible) continue;
                child.snapshot(null, delta);
                val local = value.transform(child.locator, delta);
                if (local == null && !child.locator.isEmpty()) continue;
                val transform = value.orient(local, yaw, false);
                frames.add(frame(child, event, delta, located(pos, transform).add(child.offset), transform, collisionBudget));
            }
        }
        event.getRenderState().setRenderData(FRAMES, frames);
        event.getRenderState().setRenderData(MOTION, motions);
    }

    private static @NonNull Frame frame(@NonNull Instance instance, @NonNull ExtractLevelRenderStateEvent event,
                                         float delta, @NonNull Vec3 pos, @Nullable Matrix4f locator,
                                         int @NonNull [] collisionBudget) {
        var asset = instance.asset;
        val time = instance.time(delta);
        if (asset instanceof BedrockParticles particles) {
            if (locator != null && !instance.locator.isEmpty()) locator = particles.locator(locator);
            if (instance.placement == null && instance.target != null && particles.rotate()) {
                val entity = pers.neige.engine.client.platform.ClientAccess.entity(event.getLevel(), instance.target);
                if (entity != null) locator = new Matrix4f().rotateY((float) Math.toRadians(-entity.getYRot()));
            }
            if (particles.needsBodies()) {
                if (instance.simulation == null) instance.simulation = particles.new Simulation();
                asset = instance.simulation.extract(event.getLevel(), pos, time, locator, collisionBudget, instance.metrics);
            }
        }
        return new Frame(asset, pos, time, instance.clip, instance.metrics, locator,
            asset instanceof BedrockModel ? instance.modelPose(delta) : null, instance.owner,
            instance.placement != null && !(instance.asset instanceof BedrockParticles));
    }

    // The render thread consumes only the extracted frame, never the live world or instance map.
    public void submit(@NonNull SubmitCustomGeometryEvent event) {
        val state = event.getLevelRenderState();
        val motions = state.getRenderData(MOTION);
        if (motions != null) for (val motion : motions) motion.submit(event);
        val frames = state.getRenderData(FRAMES);
        if (frames == null) return;
        val camera = state.cameraRenderState;
        val stack = event.getPoseStack();
        for (val frame : frames) {
            if (frame.owner != null && frame.owner.released()) continue;
            val asset = frame.asset;
            stack.pushPose();
            try {
                frame.metrics.submitted++;
                val relative = frame.anchor.subtract(camera.pos);
                stack.translate(relative.x, relative.y, relative.z);
                if ((asset instanceof BedrockModel || frame.placed) && frame.locator != null) stack.mulPose(frame.locator);
                int index = asset instanceof WorldSprite sprite ? sprite.frame(frame.time) : 0;
                val type = asset instanceof WorldSprite sprite ? sprite.renderType(index) : asset.renderType();
                event.getSubmitNodeCollector().submitCustomGeometry(stack, type, (pose, out) -> {
                    if (frame.owner != null && frame.owner.released()) return;
                    val matrix = new Matrix4f(pose.pose());
                    int vertices;
                    if (asset instanceof BedrockModel model) {
                        vertices = model.drawWorld(matrix, out, frame.modelPose, false);
                        if (frame.modelPose.blend() != null) frame.metrics.blendedFrames++;
                    } else if (asset instanceof BedrockParticles particles) {
                        vertices = particles.drawAt(matrix, out, frame.time, camera.orientation, frame.locator, frame.metrics);
                    } else vertices = asset.draw(matrix, out, frame.time, frame.clip, camera.orientation);
                    frame.metrics.lastPosition = frame.anchor;
                    frame.metrics.spriteFrame = index;
                    frame.metrics.vertices = vertices;
                    frame.metrics.time = frame.time;
                    frame.metrics.frames++;
                });
                if (asset instanceof BedrockModel model && model.emissive()) {
                    event.getSubmitNodeCollector().submitCustomGeometry(stack, model.emissionType(), (pose, out) -> {
                        if (frame.owner != null && frame.owner.released()) return;
                        frame.metrics.emissiveVertices = model.drawWorld(new Matrix4f(pose.pose()), out, frame.modelPose, true);
                    });
                }
            } finally {
                stack.popPose();
            }
        }
    }

    private static @NonNull JsonObject describe(@NonNull Instance value) {
        val item = new JsonObject();
        item.addProperty("id", value.id);
        if (value.asset instanceof BedrockModel model) {
            item.addProperty("model-format", model.atlas() == null ? "bedrock" : "blockbench");
            item.addProperty("model-warnings", model.warnings());
            item.addProperty("emissive-vertices", value.metrics.emissiveVertices);
        }
        item.addProperty("locator", value.locator);
        item.addProperty("age", value.age);
        if (value.actorStates != null) value.actorStates.describe(item);
        item.addProperty("frames", value.metrics.frames);
        item.addProperty("blended-frames", value.metrics.blendedFrames);
        item.addProperty("vertices", value.metrics.vertices);
        item.addProperty("sprite-frame", value.metrics.spriteFrame);
        if (value.asset instanceof BedrockParticles particles) {
            particles.describe(item, value.metrics.time);
            item.addProperty("particle-frame", value.metrics.particleFrame);
            item.addProperty("particle-width", value.metrics.particleWidth);
            item.addProperty("particle-color", value.metrics.particleColor);
            val offset = value.metrics.particleOffset;
            if (offset != null && value.metrics.vertices > 0) {
                item.addProperty("particle-dx", offset.x);
                item.addProperty("particle-dy", offset.y);
                item.addProperty("particle-dz", offset.z);
            }
        }
        if (value.simulation != null) {
            value.simulation.describe(item);
        }
        if (value instanceof WorldMotion motion) motion.describe(item);
        val position = value.metrics.lastPosition;
        if (position != null) {
            item.addProperty("x", position.x);
            item.addProperty("y", position.y);
            item.addProperty("z", position.z);
        }
        if (value.sound != null) {
            item.addProperty("sound-starts", value.sound.starts);
            item.addProperty("sound-updates", value.sound.updates);
        }
        return item;
    }

    public @NonNull JsonObject state() {
        val result = new JsonObject();
        for (val value : instances.values()) {
            val item = describe(value);
            item.addProperty("clip", value.clipName);
            item.addProperty("playback-rate", value.playbackRate);
            item.addProperty("transition-ticks", value.blendTicks);
            item.addProperty("anchor", value.target != null ? "entity" : value.fixed ? "position" : "view");
            item.addProperty("submitted", value.metrics.submitted);
            if (value.asset instanceof BedrockModel model && model.hasArms()) {
                item.addProperty("first-person-right", value.metrics.rightArmFrames);
                item.addProperty("first-person-left", value.metrics.leftArmFrames);
                item.addProperty("first-person-vertices", value.metrics.armVertices);
            }
            item.addProperty("sample-time", value.metrics.time);
            if(value instanceof LivingModel actor && actor.heldPartial>=0)
                item.addProperty("held-partial",actor.heldPartial);
            item.addProperty("events", value.eventCount);
            val attached = new com.google.gson.JsonArray();
            val trails = new com.google.gson.JsonArray();
            for (val child : value.children) {
                val state = describe(child);
                if (child instanceof EntityTrail) {
                    state.addProperty("target", child.target.toString());
                    trails.add(state);
                } else attached.add(state);
            }
            item.add("attached", attached);
            if (value instanceof LivingModel actor) {
                item.add("weapon-trails", trails);
                actor.describe(item);
                item.addProperty("model-rule", actor.selected == null ? "" : actor.selected.rule().id());
                result.add("entity:" + actor.entityId, item);
            } else if (value instanceof BlockInstance block) {
                item.addProperty("anchor", "block");
                item.addProperty("instance-id", block.selected == null ? "" : block.selected.entry().instanceId().toString());
                item.addProperty("replace", block.mask != null);
                item.addProperty("clip-start", block.clipStart);
                result.add("block:" + block.pos.toShortString(), item);
            } else if (value.scoped) {
                if (value.target != null) item.addProperty("target", value.target.toString());
                if (value.placement != null) item.addProperty("instance", value.placement.instance().toString());
                item.addProperty("body-yaw-radians", value.lastYaw);
                item.addProperty("hidden-first-person", value.hiddenInView);
                item.addProperty("render-range", value.renderRange);
                result.add(((SceneBinding) value.binding()).stateKey(), item);
            } else result.add(value.id, item);
        }
        return result;
    }
}
