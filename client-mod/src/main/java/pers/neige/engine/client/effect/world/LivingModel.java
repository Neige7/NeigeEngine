package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Consumer;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.LayerCommand;

/** Per-observer state. The live entity is only accessed on the extraction and game threads. */
final class LivingModel extends WorldEffects.Instance {
    final int entityId;
    private final boolean hideName;
    private final @NonNull String mainHand;
    private final @NonNull String offHand;
    private final @Nullable NbtCompound weapons;
    private @NonNull WeaponAnimations.Selection weaponSelection = WeaponAnimations.Selection.EMPTY;
    private @NonNull Set<String> hidden = Set.of();
    private final @NonNull List<LayerCommand.Controller> controllers;
    private final @NonNull Map<String, AnimationLayer> layers = new LinkedHashMap<>();
    private int seats;
    int seatSamples;
    int invisibleTicks;
    float heldPartial=-1;
    private int lastDrawTick=-1;
    private float lastDrawPartial;

    float holdFrom(float delta) {
        // The tick that would consume a wrapped partial may have been skipped.
        // Keep the last drawn pose when that tick still belongs to this model.
        return lastDrawTick==age ? lastDrawPartial : delta;
    }
    @Nullable EntityModelSelector.Match selected;

    LivingModel(@NonNull String id, @NonNull BedrockModel model, @NonNull NbtCompound preset,
                @NonNull NbtCompound request, @NonNull LivingEntity entity) {
        super(id, model, preset, request, Integer.MAX_VALUE, "");
        entityId = entity.getId();
        hideName = preset.getBoolean("hide-name", false);
        mainHand = preset.getString("main-hand", "");
        offHand = preset.getString("off-hand", "");
        weapons = preset.getCompound("weapon-clips");
        controllers = LayerCommand.controllers(preset);
        validate(model);
        animate(preset.getString("clip", ""));
    }

    void validate(@NonNull BedrockModel model) {
        if (!model.available()) {
            throw new IllegalArgumentException("Missing model texture");
        }
        model.checkLocator(mainHand);
        model.checkLocator(offHand);
        if (!hidden.stream().allMatch(model::hasBone)) throw new IllegalArgumentException("Missing bone");
        for (val rule : controllers) {
            if (!model.hasBone(rule.bone())) throw new IllegalArgumentException("Missing layer bone");
            checkClips(rule.states());
            if (rule.weapons() != null) {
                for (val key : rule.weapons().values().keySet()) checkClips(rule.weapons().getCompound(key));
            }
        }
        for (val layer : layers.values()) {
            if (!model.hasBone(layer.command.bone())) throw new IllegalArgumentException("Missing layer bone");
            layer.refresh(requireClip(layer.command.clip()));
        }
        seats = 0;
        while (seats < 20 && model.hasLocator("sit" + seats)) seats++;
    }

    void visible(@NonNull String bone, boolean show) {
        if (!model().hasBone(bone)) throw new IllegalArgumentException("Missing bone");
        val next = new HashSet<>(hidden);
        if (show) next.remove(bone);
        else next.add(bone);
        hidden = Set.copyOf(next);
    }

    void prepareWeapons(@NonNull LivingEntity living, boolean attack, @NonNull WeaponAnimations catalog) {
        weaponSelection = WeaponAnimations.Selection.EMPTY;
        if (!living.isAlive() || living.hurtTime > 0 || !attack && !living.isUsingItem() || !catalog.has(id)) return;
        val hand = attack ? living.getCurrentSwing().hand() : living.getUsedItemHand();
        val stack = attack ? living.getItemInHand(hand) : living.getUseItem();
        if (stack.isEmpty()) return;
        // All candidates and layers share one short-lived component view of the actual active hand.
        val view = ClientItemCondition.view(stack);
        val names = NeigeEngineMod.getTOOLTIPS().getCatalog();
        weaponSelection = catalog.select(id, attack, hand == InteractionHand.OFF_HAND ? "off" : "main",
            this::automaticLayer, item -> item.matches(view, names), this::playable);
    }

    private boolean automaticLayer(@NonNull String bone) {
        if (bone.isEmpty()) return automatic;
        val layer = layers.get(bone);
        return layer == null || !layer.manual || layer.expired(age);
    }

    private boolean playable(@NonNull String name) {
        try {
            return model().clip(name) != null;
        } catch (IllegalArgumentException invalidLocator) {
            return false;
        }
    }

    @Override
    @NonNull String stateClip(@NonNull Entity entity, boolean attack) {
        return choose(entity, attack, states, weapons, "");
    }

    private @NonNull String choose(@NonNull Entity entity, boolean attack, @NonNull NbtCompound states,
                                   @Nullable NbtCompound weapons, @NonNull String bone) {
        val redirect = weaponSelection.clip(bone);
        if (redirect != null) return redirect;
        if (weapons != null && entity instanceof LivingEntity living && living.hurtTime == 0
            && (attack || living.isUsingItem())) {
            val stack = attack ? living.getItemInHand(living.getCurrentSwing().hand()) : living.getUseItem();
            val key = BuiltInRegistries.ITEM.getKey(stack.getItem());
            val rules = key == null ? null : weapons.getCompound(key.toString());
            if (rules != null) {
                val name = rules.getString(attack ? "attack" : "use", "");
                if (!name.isEmpty()) return name;
            }
        }
        return super.stateClip(entity, attack, states);
    }

    @Override
    @Nullable Matrix4f transform(@NonNull String name, float delta) {
        if (name.isEmpty()) return null;
        val point = model().locator(name, pose(delta, 0, 0));
        val level = Minecraft.getInstance().level;
        if (point == null || level == null || !(pers.neige.engine.client.platform.ClientAccess.entity(level, target) instanceof LivingEntity living)) return null;
        return point.rotateLocalY(yaw(living, delta));
    }

    static float yaw(@NonNull LivingEntity entity, float delta) {
        return (180 - Mth.rotLerp(delta, entity.yBodyRotO, entity.yBodyRot)) * Mth.DEG_TO_RAD;
    }

    @NonNull Vec3 rotatedOffset(@NonNull LivingEntity entity, float delta) {
        return offset.yRot(yaw(entity, delta));
    }

    private void checkClips(@NonNull NbtCompound names) {
        for (val key : names.values().keySet()) requireClip(names.getString(key, ""));
    }

    private @NonNull AnimationClip requireClip(@NonNull String name) {
        val selected = model().clip(name);
        if (selected == null) throw new IllegalArgumentException("Unknown layer clip");
        return selected;
    }

    // The legacy command replaces all manual overrides, including the no-argument reset.
    void layer(@NonNull String bone, @NonNull String name) {
        if (name.isEmpty()) {
            layers.values().removeIf(layer -> layer.manual);
            return;
        }
        setLayer(new LayerCommand(bone, name, 0, 1, 0), true, true);
    }

    void changeLayer(@NonNull LayerCommand change) {
        if (!change.clip().isEmpty()) setLayer(change, true, false);
        else layers.values().removeIf(layer -> layer.manual
            && (change.bone().isEmpty() || change.bone().equals(layer.command.bone())));
    }

    private void setLayer(@NonNull LayerCommand change, boolean manual, boolean reset) {
        val bone = change.bone();
        val selected = requireClip(change.clip());
        if (!model().hasBone(bone)) throw new IllegalArgumentException("Unknown layer bone");
        if (manual) {
            val used = new HashSet<String>();
            for (val rule : controllers) used.add(rule.bone());
            if (!reset) used.addAll(layers.keySet());
            used.add(bone);
            if (used.size() > LayerCommand.LIMIT) throw new IllegalArgumentException("Layer limit");
        }
        ModelPose previous = null;
        if (change.blendTicks() > 0) {
            for (var root = bone; root != null; root = model().parent(root)) {
                val old = layers.get(root);
                if (old != null) {
                    val sample = old.sample(age, 0, hidden, 0, 0);
                    previous = new ModelPose(sample.clip(), sample.time(), sample.blend(), hidden, sample.name(),
                        Map.of(), 0, 0, age / 20f, query, variables);
                    break;
                }
            }
            if (previous == null) previous = pose(0, 0, 0);
        }
        if (reset) layers.values().removeIf(layer -> layer.manual);
        layers.put(bone, new AnimationLayer(change, selected, age, manual, previous));
    }

    void advanceLayers(@NonNull LivingEntity living, boolean attack, @NonNull Consumer<AnimationClip.Cue> fire) {
        if (layers.isEmpty() && controllers.isEmpty()) return;
        for (val rule : controllers) {
            val old = layers.get(rule.bone());
            if (old != null && old.manual && !old.expired(age)) continue;
            val name = choose(living, attack, rule.states(), rule.weapons(), rule.bone());
            if (old == null || old.manual || !old.command.clip().equals(name)) setLayer(rule.play(name), false, false);
        }
        val iterator = layers.values().iterator();
        while (iterator.hasNext()) {
            val layer = iterator.next();
            if (layer.expired(age)) iterator.remove();
            else layer.advance(age, fire);
        }
    }

    private @NonNull BedrockModel model() { return (BedrockModel) asset; }

    private @NonNull ModelPose pose(float delta, int light, int overlay) {
        if (heldPartial>=0) delta=heldPartial;
        Map<String, ModelPose> samples = Map.of();
        if (!layers.isEmpty()) {
            val active = new LinkedHashMap<String, ModelPose>(layers.size());
            for (val layer : layers.values()) {
                active.put(layer.command.bone(), layer.sample(age, delta, hidden, light, overlay));
            }
            samples = Map.copyOf(active);
        }
        float time = time(delta);
        if (clip != null && clip.cues().isEmpty()) {
            time = pers.neige.engine.client.effect.camera.CameraImpact.pose(entityId, clipName, playbackRate, time);
        }
        return new ModelPose(clip, time, blend(delta), hidden, clipName, samples, light, overlay,
            (age + delta) / 20f, query, variables);
    }

    static boolean visible(@NonNull LivingEntity entity) {
        return entity.isAlive() && !entity.isInvisible() && !entity.isSpectator();
    }

    static boolean visible(@NonNull LivingEntity entity, @NonNull LivingEntityRenderState state) {
        return !state.isInvisible && !state.isInvisibleToPlayer && visible(entity);
    }

    private @Nullable LivingFrame.Hand hand(@NonNull LivingEntity entity, @NonNull String locator,
                                            boolean main, @NonNull ModelPose pose) {
        if (locator.isEmpty()) return null;
        val arm = main ? entity.getMainArm() : entity.getMainArm().getOpposite();
        val stack = entity.getItemHeldByArm(arm);
        if (stack.isEmpty()) return null;
        val transform = model().locator(locator, pose);
        if (transform == null) return null;
        val view = arm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        return LivingFrame.hand(entity, stack, view, transform.scale(16));
    }

    void extract(@NonNull LivingEntity entity, @NonNull LivingEntityRenderState state, float delta, ItemModels items) {
        if (entityId != entity.getId() || !visible(entity, state)) return;
        lastDrawTick = age;
        lastDrawPartial = heldPartial >= 0 ? heldPartial : delta;
        snapshot(entity, lastDrawPartial);
        var pose = pose(delta, state.lightCoords, LivingFrame.overlay(entity, state));
        LivingFrame.Hand primary = null;
        if (!mainHand.isEmpty()) {
            val fitted = items.lookup(entity.getMainHandItem(), "actor");
            if (fitted != null && model().hasLocator(fitted.locator)) {
                var point = model().locator(fitted.locator, pose);
                if (point != null) {
                    if (!fitted.palm.isEmpty() && model().hasLocator(fitted.palm) && model().hasLocator(fitted.support)) {
                        val primaryGrip = model().locator(fitted.palm, pose);
                        val secondGrip = model().locator(fitted.support, pose);
                        if (primaryGrip != null && secondGrip != null) {
                            point = GripFit.apply(point, primaryGrip, secondGrip, fitted.reach);
                        }
                    }
                    val motion = HeldMotion.sample(entity, fitted);
                    primary = LivingFrame.fitted(entity, point.scale(16),
                        motion == null ? fitted : motion.model(), motion == null ? items.time : motion.seconds());
                    if (!fitted.maskBone.isEmpty() && model().hasBone(fitted.maskBone)) {
                        // The mount may itself carry an embedded prop. Keep its parent transform for this frame.
                        var excluded = new HashSet<>(pose.hidden());
                        excluded.add(fitted.maskBone);
                        pose = new ModelPose(pose.clip(), pose.time(), pose.blend(), Set.copyOf(excluded),
                                pose.name(), pose.layers(), pose.light(), pose.overlay(),
                                pose.elapsed(), pose.query(), pose.variables());
                    }
                }
            }
        }
        if (primary == null) primary = hand(entity, mainHand, true, pose);
        val frame = new LivingFrame(model(), pose, offset, primary, hand(entity, offHand, false, pose), metrics);
        state.setRenderData(LivingFrame.MODEL, frame);
        if (hideName) {
            state.nameTag = null;
            state.scoreText = null;
        }
    }

    void seat(@NonNull LivingEntity mount, @NonNull LivingEntity passenger, @NonNull LivingEntityRenderState state, float delta) {
        if (seats == 0 || !visible(mount) || entityId != mount.getId() || !visible(passenger, state)) return;
        int index = mount.getPassengers().indexOf(passenger);
        if (index < 0 || index >= seats) return;
        snapshot(mount, delta);
        val point = model().locator("sit" + index, pose(delta, 0, 0));
        if (point == null) return;
        val yaw = yaw(mount, delta);
        val transform = new Matrix4f().rotateY(yaw).translate((float) offset.x, (float) offset.y, (float) offset.z).mul(point);
        val position = mount.getPosition(delta).add(transform.m30(), transform.m31(), transform.m32());
        state.passengerOffset = position.subtract(new Vec3(state.x, state.y, state.z));
        val tilt = transform.getUnnormalizedRotation(new Quaternionf()).rotateY(-yaw);
        state.setRenderData(LivingFrame.SEAT, tilt);
        seatSamples++;
    }

    void describe(@NonNull JsonObject data) {
        data.addProperty("entity-id", entityId);
        weaponSelection.describe(data);
        data.addProperty("hidden", hidden.size());
        val samples = metrics.layers;
        val current = new JsonObject();
        val blending = new JsonObject();
        samples.forEach((bone, sample) -> {
            current.addProperty(bone, sample.name());
            if (sample.blend() != null) blending.addProperty(bone, sample.blend().weight());
        });
        data.add("layers", current);
        data.add("layer-blends", blending);
        val single = samples.size() == 1 ? samples.keySet().iterator().next() : "";
        data.addProperty("layer", single.isEmpty() ? "" : samples.get(single).name());
        data.addProperty("layer-bone", single);
        data.addProperty("seat-samples", seatSamples);
        data.addProperty("invisible-ticks", invisibleTicks);
        data.addProperty("hand-items", metrics.handItems);
        data.addProperty("name-visible", metrics.nameVisible);
    }
}
