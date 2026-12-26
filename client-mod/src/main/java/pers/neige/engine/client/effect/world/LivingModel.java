package pers.neige.engine.client.effect.world;

import com.google.gson.JsonObject;
import java.util.ArrayDeque;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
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
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;
import org.joml.Matrix4f;
import org.joml.Quaternionf;
import pers.neige.engine.client.effect.AnimationClip;
import pers.neige.engine.client.NeigeEngineMod;
import pers.neige.engine.client.gui.tooltip.ClientItemCondition;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.LayerCommand;
import pers.neige.engine.common.network.WeaponActionCommand;

/** Per-observer state. The live entity is only accessed on the extraction and game threads. */
final class LivingModel extends WorldEffects.Instance {
    final int entityId;
    private final boolean hideName;
    private final @NonNull String mainHand;
    private final @NonNull String offHand;
    private final @Nullable NbtCompound weapons;
    private @NonNull WeaponAnimations.Selection weaponSelection = WeaponAnimations.Selection.EMPTY;
    final WeaponTrack weapon = new WeaponTrack();
    record Shot(String trail, UUID target, int deadline) {}
    final ArrayDeque<Shot> shots = new ArrayDeque<>();
    private @NonNull Set<String> hidden = Set.of();
    private final @NonNull List<LayerCommand.Controller> controllers;
    private final @NonNull Map<String, AnimationLayer> layers = new LinkedHashMap<>();
    private @Nullable PlayerMotion motion;
    private @Nullable PlayerSignals signals;
    private @Nullable PlayerDynamics dynamics;
    private final boolean remotePlayer;
    PlayerSignals.@Nullable Flight flight;
    private boolean manualClip;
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
        remotePlayer = entity instanceof net.minecraft.client.player.RemotePlayer;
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
        if (model.rig == null) {
            model.checkLocator(mainHand);
            model.checkLocator(offHand);
        }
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
        motion = model.motion == null ? null : new PlayerMotion(model.motion, model.controls, model.ysmGrips());
        signals = model.controls == null ? null : new PlayerSignals();
        dynamics = model.dynamics == null ? null : new PlayerDynamics(model.dynamics);
        flight = null;
        seats = 0;
        while (seats < 20 && model.hasLocator("sit" + seats)) seats++;
    }

    boolean flight(boolean flying, boolean canFly) {
        // Both ordinary state clips and player motion can use flight without a controller.
        if (!remotePlayer) return false;
        flight = new PlayerSignals.Flight(flying, canFly);
        return true;
    }

    boolean emote(String name) {
        return motion != null && motion.controllers != null && motion.controllers.request(name, manualClip);
    }

    void manualClip(boolean manual) {
        manualClip = manual;
        resetControllers();
    }

    private void resetControllers() {
        resetWeapon();
        if (signals != null) signals.reset();
        if (dynamics != null) dynamics.reset();
        if (motion != null && motion.controllers != null) motion.controllers.reset();
    }

    @Override
    void close() {
        resetControllers();
        super.close();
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

    private void endWeapon(boolean cancel) {
        weapon.stop(cancel);
        children.removeIf(child -> child.closeScope(WorldEffects.Scope.WEAPON));
    }

    void resetWeapon() {
        endWeapon(true);
        shots.clear();
        children.removeIf(child -> child.closeScope(WorldEffects.Scope.PROJECTILE));
    }

    private boolean eligible(LivingEntity living) {
        return !manualClip && visible(living) && living.hurtTime == 0 && !living.isSleeping();
    }

    private static String key(ItemStack stack) {
        val key = stack.isEmpty() ? null : BuiltInRegistries.ITEM.getKey(stack.getItem());
        return key == null ? "" : key.toString();
    }

    private static ItemStack held(LivingEntity living, String hand) {
        return "off".equals(hand) ? living.getOffhandItem() : living.getMainHandItem();
    }

    private WeaponActions.@Nullable Choice select(WeaponActions catalog, String phase, String hand, ItemStack stack) {
        if (stack.isEmpty()) return null;
        val view = ClientItemCondition.view(stack);
        val names = NeigeEngineMod.getTOOLTIPS().getCatalog();
        return catalog.select(id, phase, hand, item -> item.matches(view, names), model()::clip);
    }

    boolean weaponAction(WeaponActionCommand command, LivingEntity living, WeaponActions catalog) {
        if (!catalog.has(id)) return false;
        val hand = command.hand();
        val stack = held(living, hand);
        val equipped = key(stack);
        if (!weapon.accept(command, equipped)) return false;
        if ("cancel".equals(command.phase())) {
            if (weapon.charging() && command.hand().equals(weapon.hand()) && command.item().equals(weapon.item())) {
                endWeapon(true);
            }
            return true;
        }
        if (!eligible(living)) return false;
        val item = command.item();
        val phase = command.phase();
        val chargingSameItem = weapon.charging() && hand.equals(weapon.hand()) && item.equals(weapon.item());
        // Release decisions reuse predicates evaluated against the real stack at charge start.
        var choice = "release".equals(phase) ? weapon.cachedRelease(command) : null;
        if (choice == null && item.equals(equipped)) choice = select(catalog, phase, hand, stack);
        if ("charge".equals(phase)) {
            val release = select(catalog, "release", hand, stack);
            if (choice == null && release == null) return false;
            endWeapon(false);
            return weapon.beginCharge(hand, item, age, choice, release);
        }
        if (choice == null) {
            if (chargingSameItem) endWeapon(false);
            return false;
        }
        endWeapon(false);
        weapon.begin(phase, hand, item, age, choice, null, command.projectile());
        if (command.projectile() != null && !choice.trail().isBlank() && shots.size() < 8) {
            shots.add(new Shot(choice.trail(), command.projectile(), age + 20));
        }
        return true;
    }

    void advanceWeapon(LivingEntity living, boolean attack, WeaponActions catalog,
                       Consumer<String> blade, Consumer<AnimationClip.Cue> fire) {
        val swing = attack && weapon.swing(((SwingTracker) living).neigeengine$swingTick());
        if (!eligible(living)) {
            if (weapon.active()) endWeapon(true);
            return;
        }
        if (weapon.abandoned(age, living.isUsingItem()
            && (living.getUsedItemHand() == InteractionHand.OFF_HAND) == "off".equals(weapon.hand()))) endWeapon(true);
        if (weapon.expired(age)) endWeapon(false);
        if ((weapon.charging() || weapon.striking()) && !weapon.item().equals(key(held(living, weapon.hand())))) {
            endWeapon(true);
        }
        if (swing && !weapon.charging()) {
            val hand = living.getCurrentSwing().hand() == InteractionHand.OFF_HAND ? "off" : "main";
            val stack = held(living, hand);
            val choice = select(catalog, "strike", hand, stack);
            if (choice != null) {
                endWeapon(false);
                weapon.begin("strike", hand, key(stack), age, choice, null, null);
                if (!choice.trail().isBlank()) blade.accept(choice.trail());
            }
        }
        weapon.advance(age, fire);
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
        if (motion != null && entity instanceof LivingEntity living && living.hurtTime == 0 && living.isAlive()) {
            val name = motion.special(living, flight);
            if (name != null) return name;
        }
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
        if (dynamics != null) {
            val mount = living.getVehicle();
            dynamics.tick(living.getId(), living.tickCount, living.getX(), living.getY(), living.getZ(),
                living.getYRot(), living.getXRot(), mount == null ? -1 : mount.getId(), living.isSleeping());
        }
        if (motion != null) {
            motion.advance(living, attack, automatic, age, query, variables);
            if (!manualClip && motion.controllers != null && signals != null) {
                motion.controllers.advance(age, signals.capture(living, attack, flight), query, variables);
            }
        }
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
        List<PlayerMotion.Sample> overlays = motion == null ? List.of() : motion.sample(age + delta);
        overlays = weapon.sample(overlays, age + delta);
        val frame = dynamics == null ? null : dynamics.frame(delta);
        Map<String, ModelPose> samples = Map.of();
        if (!layers.isEmpty()) {
            val active = new LinkedHashMap<String, ModelPose>(layers.size());
            for (val layer : layers.values()) {
                active.put(layer.command.bone(), layer.sample(age, delta, hidden, light, overlay).withMotion(overlays, frame));
            }
            samples = Map.copyOf(active);
        }
        float time = time(delta);
        if (clip != null && clip.cues().isEmpty()) {
            time = pers.neige.engine.client.effect.camera.CameraImpact.pose(entityId, clipName, playbackRate, time);
        }
        return new ModelPose(clip, time, blend(delta), hidden, clipName, samples, light, overlay,
            (age + delta) / 20f, query, variables, overlays, frame);
    }

    static boolean visible(@NonNull LivingEntity entity) {
        return entity.isAlive() && !entity.isInvisible() && !entity.isSpectator();
    }

    static boolean visible(@NonNull LivingEntity entity, @NonNull LivingEntityRenderState state) {
        return !state.isInvisible && !state.isInvisibleToPlayer && visible(entity);
    }

    private @Nullable LivingFrame.Hand hand(@NonNull LivingEntity entity, @NonNull String locator,
                                            boolean main, @NonNull ModelPose pose, float delta) {
        val arm = main ? entity.getMainArm() : entity.getMainArm().getOpposite();
        val rig = model().rig;
        val hand = rig == null ? null : arm == HumanoidArm.RIGHT ? rig.right() : rig.left();
        if (hand == null && locator.isEmpty()) return null;
        val stack = entity.getItemHeldByArm(arm);
        if (stack.isEmpty()) return null;
        PlayerRig.Placement placement = null;
        boolean using = false;
        if (hand != null) {
            if (!hand.items().isEmpty()) {
                val key = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
                using = entity.isUsingItem() && (entity.getUsedItemHand() == InteractionHand.MAIN_HAND) == main;
                if (key != null) placement = hand.select(key.toString(), using);
                if (placement != null && model().ysmGrips() && "minecraft:bow".equals(key.toString())) {
                    if (!using && motion != null && motion.hiddenBow(arm == HumanoidArm.RIGHT, age + delta)) return null;
                    String marker = arm == HumanoidArm.RIGHT ? "right_bow" : "left_bow";
                    if (model().hasLocator(marker)) locator = marker;
                } else if (placement != null) locator = hand.anchor();
            }
            if (hand.items().isEmpty() || !model().hasLocator(locator)) locator = hand.anchor();
        } else if (rig != null && !model().hasLocator(locator)) return null;
        val transform = model().locator(locator, pose);
        if (transform == null) return null;
        if (placement != null) {
            val other = arm == HumanoidArm.RIGHT ? rig.left() : rig.right();
            val support = other == null || placement.span() == null ? null : model().locator(other.anchor(), pose);
            if (placement.apply(transform, support, using ? entity.getTicksUsingItem() + delta : 1) == null) return null;
        }
        val view = arm == HumanoidArm.RIGHT ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND;
        return LivingFrame.hand(entity, stack, view, transform.scale(16));
    }

    void extract(@NonNull LivingEntity entity, @NonNull LivingEntityRenderState state, float delta, ItemModels items) {
        if (entityId != entity.getId() || !visible(entity, state)) return;
        lastDrawTick = age;
        lastDrawPartial = heldPartial >= 0 ? heldPartial : delta;
        snapshot(entity, lastDrawPartial);
        var pose = pose(delta, state.lightCoords, LivingFrame.overlay(entity, state));
        val rig = model().rig;
        boolean left = (motion != null || rig != null && rig.hasHands()) && entity.getMainArm() == HumanoidArm.LEFT;
        val primaryLocator = left ? offHand : mainHand;
        val secondaryLocator = left ? mainHand : offHand;
        // An explicitly fitted actor item takes precedence over the generic hand placement.
        LivingFrame.Hand primary = null;
        if (!primaryLocator.isEmpty()) {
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
                                pose.elapsed(), pose.query(), pose.variables(), pose.motion(), pose.dynamics());
                    }
                }
            }
        }
        if (primary == null) primary = hand(entity, primaryLocator, true, pose, lastDrawPartial);
        val frame = new LivingFrame(model(), pose, offset, primary,
            hand(entity, secondaryLocator, false, pose, lastDrawPartial), metrics);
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
        if (dynamics != null) data.add("player-dynamics", dynamics.describe());
        if (motion != null) {
            data.addProperty("player-motion-version", motion.version());
            data.add("player-motion", motion.describe(age));
            if (motion.controllers != null) motion.controllers.describe(data);
        }
        weaponSelection.describe(data);
        weapon.describe(data);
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
        val rig = model().rig;
        if (rig != null) {
            data.addProperty("rig-anchors", rig.anchors());
            if (rig.right() != null) data.addProperty("rig-right", rig.right().anchor());
            if (rig.left() != null) data.addProperty("rig-left", rig.left().anchor());
        }
        data.addProperty("hand-items", metrics.handItems);
        data.addProperty("name-visible", metrics.nameVisible);
    }
}
