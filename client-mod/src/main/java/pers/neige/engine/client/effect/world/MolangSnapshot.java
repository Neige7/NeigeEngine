package pers.neige.engine.client.effect.world;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.ambient.Bat;
import net.minecraft.world.entity.animal.allay.Allay;
import net.minecraft.world.entity.animal.axolotl.Axolotl;
import net.minecraft.world.entity.animal.camel.Camel;
import net.minecraft.world.entity.animal.equine.AbstractChestedHorse;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.animal.feline.Cat;
import net.minecraft.world.entity.animal.fox.Fox;
import net.minecraft.world.entity.animal.frog.Frog;
import net.minecraft.world.entity.animal.panda.Panda;
import net.minecraft.world.entity.animal.parrot.Parrot;
import net.minecraft.world.entity.animal.polarbear.PolarBear;
import net.minecraft.world.entity.animal.rabbit.Rabbit;
import net.minecraft.world.entity.animal.sheep.Sheep;
import net.minecraft.world.entity.animal.sniffer.Sniffer;
import net.minecraft.world.entity.animal.turtle.Turtle;
import net.minecraft.world.entity.animal.wolf.Wolf;
import net.minecraft.world.entity.boss.enderdragon.EndCrystal;
import net.minecraft.world.entity.boss.wither.WitherBoss;
import net.minecraft.world.entity.item.PrimedTnt;
import net.minecraft.world.entity.monster.Blaze;
import net.minecraft.world.entity.monster.Creeper;
import net.minecraft.world.entity.monster.ElderGuardian;
import net.minecraft.world.entity.monster.Enderman;
import net.minecraft.world.entity.monster.Ravager;
import net.minecraft.world.entity.monster.cubemob.Slime;
import net.minecraft.world.entity.monster.hoglin.Hoglin;
import net.minecraft.world.entity.monster.illager.SpellcasterIllager;
import net.minecraft.world.entity.monster.piglin.AbstractPiglin;
import net.minecraft.world.entity.monster.piglin.Piglin;
import net.minecraft.world.entity.monster.piglin.PiglinArmPose;
import net.minecraft.world.entity.monster.spider.Spider;
import net.minecraft.world.entity.monster.warden.Warden;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.monster.zombie.ZombieVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.entity.raid.Raider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import org.jetbrains.annotations.Nullable;

/** Capture only inputs referenced by this model before the render pass. No entity escapes into a track. */
final class MolangSnapshot {
    private static final EquipmentSlot @NonNull [] ARMOR = {
        EquipmentSlot.HEAD, EquipmentSlot.CHEST, EquipmentSlot.LEGS, EquipmentSlot.FEET
    };
    private static final String @NonNull [] SLOTS = {
        "slot.armor.head", "slot.armor.chest", "slot.armor.legs", "slot.armor.feet"
    };
    private MolangSnapshot() {}

    static @NonNull Map<String, ?> capture(@NonNull BedrockModel model, WorldEffects.@NonNull Instance instance,
                                         @Nullable Entity entity, float delta, float elapsed) {
        val out = new HashMap<String, Object>(model.constants);
        val mc = Minecraft.getInstance();
        val level = mc.level;
        val camera = mc.gameRenderer.mainCamera();
        val position = entity == null ? instance.origin : entity.getPosition(delta);
        if (level != null && instance.variables.needsBlocks()) {
            val origin = BlockPos.containing(position);
            instance.variables.captureBlocks(block -> {
                if (Math.abs((long) block.x()) > 30000000 || Math.abs((long) block.z()) > 30000000) return null;
                val pos = block.relative() ? origin.offset(block.x(), block.y(), block.z())
                    : new BlockPos(block.x(), block.y(), block.z());
                if (!level.hasChunkAt(pos)) return null;
                if (block.height()) return level.getHeight(block.solid() ? Heightmap.Types.MOTION_BLOCKING
                    : Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ());
                val state = level.getBlockState(pos);
                return state.typeHolder().tags().map(tag -> tag.location().toString()).toList();
            });
        }
        val flight = instance instanceof LivingModel modelActor ? modelActor.flight : null;
        val vehicle = entity == null ? null : entity.getVehicle();
        val rider = entity == null || entity.getPassengers().isEmpty() ? null : entity.getPassengers().get(0);
        float stateTime = (instance.age - instance.clipStart + delta) / 20;
        for (val key : model.inputs) {
            Object v = switch (key) {
                case "q.position" -> vector(position);
                case "q.block_state" -> {
                    val pos = BlockPos.containing(position);
                    if (level == null || !level.hasChunkAt(pos)) yield null;
                    val properties = new HashMap<String, Object>();
                    val state = level.getBlockState(pos);
                    for (val property : state.getProperties()) {
                        val value = state.getValue(property);
                        properties.put(property.getName(), value instanceof Enum<?> ? value.toString() : value);
                    }
                    yield properties;
                }
                case "q.frame_alpha", "c.frame_alpha" -> delta;
                case "c.is_player_flying" -> {
                    if (flight != null) yield flight.flying();
                    yield model.controls != null && entity instanceof Player player && entity == mc.player
                        ? player.getAbilities().flying : null;
                }
                case "q.can_fly" -> {
                    if (flight != null) yield flight.canFly();
                    yield entity == null ? null : entityValue(key, entity, delta);
                }
                case "q.delta_time" -> elapsed;
                case "q.state_time" -> stateTime;
                case "q.all_animations_finished", "q.any_animation_finished" ->
                    instance.clip != null && stateTime >= instance.clip.duration();
                case "q.is_in_ui" -> false;
                case "q.is_first_person", "v.is_first_person", "c.is_first_person" -> mc.options.getCameraType().isFirstPerson();
                case "q.client_max_render_distance" -> mc.options.getEffectiveRenderDistance() * 16;
                case "q.distance_from_camera" -> position.distanceTo(camera.position());
                case "q.camera_rotation" -> List.of(camera.xRot(), camera.yRot());
                case "q.rotation_to_camera" -> rotation(camera.position().subtract(position));
                case "q.actor_count" -> level == null ? null : level.getEntityCount();
                case "q.graphics_mode_is_any" -> mc.options.graphicsPreset().get().name().toLowerCase(java.util.Locale.ROOT);
                case "q.last_input_mode_is_any" -> switch (mc.getLastInputType()) {
                    case MOUSE, KEYBOARD_ARROW, KEYBOARD_TAB -> "keyboard_and_mouse";
                    default -> null;
                };
                case "q.cardinal_player_facing" -> mc.player == null ? null : entityValue("q.cardinal_facing", mc.player, delta);
                case "q.time_of_day" -> level == null ? null : Math.floorMod(level.getOverworldClockTime(), 24000) / 24000f;
                case "q.day" -> level == null ? null : Math.floorDiv(level.getOverworldClockTime(), 24000);
                case "q.time_stamp" -> level == null ? null : level.getGameTime();
                case "q.moon_phase" -> level == null ? null : Math.floorMod(Math.floorDiv(level.getOverworldClockTime(), 24000), 8);
                case "q.moon_brightness" -> level == null ? null :
                    Math.abs(Math.floorMod(Math.floorDiv(level.getOverworldClockTime(), 24000), 8) - 4) * .25f;
                case "q.ride_head_x_rotation", "q.ride_body_x_rotation" -> vehicle == null ? null : vehicle.getXRot();
                case "q.ride_head_y_rotation" -> vehicle == null ? null : vehicle.getYHeadRot();
                case "q.ride_body_y_rotation" -> vehicle == null ? null : vehicle.getYRot();
                case "q.rider_head_x_rotation", "q.rider_body_x_rotation" -> rider == null ? null : rider.getXRot();
                case "q.rider_head_y_rotation" -> rider == null ? null : rider.getYHeadRot();
                case "q.rider_body_y_rotation" -> rider == null ? null : rider.getYRot();
                case "c.vehicle" -> reference(vehicle, delta);
                case "c.player" -> reference(mc.player, delta);
                case "c.riders" -> {
                    val passengers = new ArrayList<Object>();
                    if (entity != null) for (val e : entity.getPassengers()) {
                        if (passengers.size() >= 32) break;
                        passengers.add(reference(e, delta));
                    }
                    yield passengers;
                }
                default -> entity == null ? null : entityValue(key, entity, delta);
            };
            if (v != null) out.put(key, v);
        }
        return out;
    }

    private static @Nullable Map<String, Object> reference(@Nullable Entity entity, float delta) {
        if (entity == null) return null;
        val result = new HashMap<String, Object>();
        result.put("q.position", vector(entity.getPosition(delta)));
        result.put("q.life_time", (entity.tickCount + delta) / 20);
        result.put("q.is_alive", entity.isAlive());
        result.put("q.is_on_ground", entity.onGround());
        result.put("q.is_sneaking", entity.isCrouching());
        result.put("q.is_sprinting", entity.isSprinting());
        result.put("q.is_swimming", entity.isSwimming());
        result.put("q.head_y_rotation", entity.getYHeadRot());
        result.put("q.head_x_rotation", entity.getXRot());
        if (entity instanceof LivingEntity actor) {
            result.put("q.health", actor.getHealth());
            result.put("q.max_health", actor.getMaxHealth());
            result.put("q.body_y_rotation", actor.yBodyRot);
        }
        return result;
    }

    private static @NonNull List<Double> vector(@NonNull Vec3 v) { return List.of(v.x, v.y, v.z); }

    private static @NonNull List<Double> rotation(@NonNull Vec3 d) {
        return List.of(-Math.toDegrees(Math.atan2(d.y, Math.hypot(d.x, d.z))), Math.toDegrees(Math.atan2(-d.x, d.z)));
    }

    private static @Nullable Object entityValue(@NonNull String key, @NonNull Entity entity, float delta) {
        return switch (key) {
            case "q.position_delta" -> vector(entity.position().subtract(entity.xo, entity.yo, entity.zo));
            case "q.movement_direction" -> vector(entity.position().subtract(entity.xo, entity.yo, entity.zo).normalize());
            case "q.cardinal_facing" -> entity.getNearestViewDirection().get3DDataValue();
            case "q.cardinal_facing_2d" -> entity.getDirection().get3DDataValue();
            case "q.yaw_speed" -> net.minecraft.util.Mth.wrapDegrees(entity.getYRot() - entity.yRotO) * 20;
            case "q.is_local_player" -> entity == Minecraft.getInstance().player;
            case "q.is_owner_identifier_any" -> BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString();
            case "q.scoreboard" -> {
                // Read synchronized scores without creating a missing objective or entry.
                val board = entity.level().getScoreboard();
                val scores = new HashMap<String, Integer>();
                int checked = 0;
                for (val objective : board.getObjectives()) {
                    if (++checked > 128) break;
                    val score = board.getPlayerScoreInfo(entity, objective);
                    if (score != null) scores.put(objective.getName(), score.value());
                }
                yield scores;
            }
            case "q.is_name_any" -> entity.getName().getString();
            case "q.has_any_family" -> List.of(BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).getPath(),
                BuiltInRegistries.ENTITY_TYPE.getKey(entity.getType()).toString());
            case "q.is_in_water", "q.is_in_contact_with_water" -> entity.isInWater();
            case "q.is_in_lava" -> entity.isInLava();
            case "q.is_in_water_or_rain" -> entity.isInWaterOrRain();
            case "q.head_is_in_water" -> entity.isUnderWater();
            case "q.is_breathing" -> entity.getAirSupply() > 0;
            case "q.is_onfire", "q.is_on_fire" -> entity.isOnFire();
            case "q.on_fire_time" -> Math.max(0, entity.getRemainingFireTicks()) / 20f;
            case "q.is_fire_immune" -> entity.fireImmune();
            case "q.is_invisible" -> entity.isInvisible();
            case "q.is_silent" -> entity.isSilent();
            case "q.is_spectator" -> entity.isSpectator();
            case "q.is_crawling" -> entity.isVisuallyCrawling();
            case "q.is_riding" -> entity.isPassenger();
            case "q.is_riding_any_entity_of_type" -> entity.getVehicle() == null ? null
                : BuiltInRegistries.ENTITY_TYPE.getKey(entity.getVehicle().getType()).toString();
            case "q.has_rider" -> entity.isVehicle();
            case "q.has_player_rider" -> entity.getPassengers().stream().anyMatch(Player.class::isInstance);
            case "q.has_gravity" -> !entity.isNoGravity();
            case "q.has_collision" -> !entity.noPhysics;
            case "q.modified_distance_moved", "q.walk_distance" -> entity.moveDist;
            case "q.is_sitting" -> entity instanceof TamableAnimal pet && pet.isInSittingPose()
                || entity instanceof Panda panda && panda.isSitting() || entity instanceof Fox fox && fox.isSitting();
            case "q.has_owner" -> entity instanceof TamableAnimal pet && pet.getOwnerReference() != null;
            case "q.is_tamed" -> entity instanceof TamableAnimal pet && pet.isTame()
                || entity instanceof AbstractHorse horse && horse.isTamed();
            case "q.is_in_love" -> entity instanceof Animal animal && animal.isInLove();
            case "q.is_leashed" -> entity instanceof net.minecraft.world.entity.Leashable leashable && leashable.isLeashed();
            case "q.is_sheared" -> entity instanceof Sheep sheep && sheep.isSheared();
            case "q.is_grazing" -> entity instanceof Sheep sheep && sheep.getHeadEatPositionScale(delta) > 0
                || entity instanceof AbstractHorse horse && horse.isEating();
            case "q.is_powered", "q.is_charged" -> entity instanceof Creeper creeper && creeper.isPowered()
                || entity instanceof WitherBoss wither && wither.isPowered() || entity instanceof Blaze blaze && blaze.isOnFire();
            case "q.is_charging" -> entity instanceof Piglin piglin
                && piglin.getArmPose() == PiglinArmPose.CROSSBOW_CHARGE;
            case "q.is_admiring" -> entity instanceof Piglin piglin && piglin.getArmPose() == PiglinArmPose.ADMIRING_ITEM;
            case "q.is_carrying_block" -> entity instanceof Enderman mob && mob.getCarriedBlock() != null;
            case "q.is_illager_captain" -> entity instanceof Raider raider && raider.isPatrolLeader();
            case "q.is_stunned" -> entity instanceof Ravager ravager && ravager.getStunnedTick() > 0;
            case "q.is_transforming" -> entity instanceof ZombieVillager villager && villager.isConverting()
                || entity instanceof Zombie zombie && zombie.isUnderWaterConverting()
                || entity instanceof Hoglin hoglin && hoglin.isConverting()
                || entity instanceof AbstractPiglin piglin && piglin.isConverting();
            case "q.is_shield_powered" -> entity instanceof WitherBoss wither && wither.isPowered();
            case "q.show_bottom" -> entity instanceof EndCrystal crystal && crystal.showsBottom();
            case "q.fuse_time" -> entity instanceof PrimedTnt tnt ? tnt.getFuse() : null;
            case "q.anger_level" -> entity instanceof Warden warden ? warden.getClientAngerLevel() : null;
            case "q.is_roaring" -> entity instanceof Warden warden && warden.roarAnimationState.isStarted();
            case "q.is_emerging" -> entity instanceof Warden warden && warden.emergeAnimationState.isStarted();
            case "q.is_sonic_boom" -> entity instanceof Warden warden && warden.sonicBoomAnimationState.isStarted();
            case "q.is_digging" -> entity instanceof Warden warden && warden.diggingAnimationState.isStarted()
                || entity instanceof Sniffer sniffer && sniffer.diggingAnimationState.isStarted();
            case "q.is_sniffing" -> entity instanceof Warden warden && warden.sniffAnimationState.isStarted()
                || entity instanceof Sniffer sniffer && sniffer.sniffingAnimationState.isStarted();
            case "q.is_scenting" -> entity instanceof Sniffer sniffer && sniffer.scentingAnimationState.isStarted();
            case "q.is_rising" -> entity instanceof Sniffer sniffer && sniffer.risingAnimationState.isStarted();
            case "q.is_croaking" -> entity instanceof Frog frog && frog.croakAnimationState.isStarted();
            case "q.is_eating_mob" -> entity instanceof Frog frog && frog.tongueAnimationState.isStarted();
            case "q.is_jumping" -> entity instanceof Frog frog ? frog.jumpAnimationState.isStarted()
                : entity instanceof Rabbit rabbit ? rabbit.getJumpCompletion(delta) > 0
                : entity instanceof LivingEntity living && living.isJumping();
            case "q.can_dash" -> entity instanceof Camel;
            case "q.has_dash_cooldown" -> entity instanceof Camel camel && camel.getJumpCooldown() > 0;
            case "q.can_climb" -> entity instanceof Spider || entity instanceof LivingEntity living && living.onClimbable();
            case "q.can_swim" -> entity instanceof Player || entity instanceof Mob mob && (mob.getNavigation().canFloat()
                || mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.WaterBoundPathNavigation);
            case "q.can_walk" -> entity instanceof Player || entity instanceof Mob mob
                && mob.getNavigation() instanceof net.minecraft.world.entity.ai.navigation.GroundPathNavigation;
            case "q.trade_tier" -> entity instanceof Villager villager ? villager.getVillagerData().level() : 0;
            case "q.max_trade_tier" -> entity instanceof Villager ? 5 : 0;
            case "q.variant" -> {
                if (entity instanceof Axolotl axolotl) yield axolotl.getVariant().getId();
                if (entity instanceof Parrot parrot) yield parrot.getVariant().getId();
                if (entity instanceof Horse horse) yield horse.getVariant().ordinal();
                if (entity instanceof Fox fox) yield fox.getVariant().ordinal();
                if (entity instanceof Rabbit rabbit) yield rabbit.getVariant().ordinal();
                yield null;
            }
            case "q.mark_variant" -> entity instanceof Horse horse ? horse.getMarkings().ordinal() : null;
            case "q.current_squish_value" -> entity instanceof Slime slime ? slime.squish : 0;
            case "q.previous_squish_value" -> entity instanceof Slime slime ? slime.oSquish : 0;
            case "q.has_cape" -> entity instanceof net.minecraft.client.player.AbstractClientPlayer player
                && player.getSkin().cape() != null;
            case "q.is_angry" -> entity instanceof Wolf wolf ? wolf.isAngry() : entity instanceof Mob mob && mob.isAggressive();
            case "q.is_critical" -> entity instanceof AbstractArrow arrow && arrow.isCritArrow();
            case "q.shake_time" -> entity instanceof AbstractArrow arrow ? arrow.shakeTime : 0;
            case "q.is_elder" -> entity instanceof ElderGuardian;
            case "q.is_casting" -> entity instanceof SpellcasterIllager caster && caster.isCastingSpell();
            case "q.is_celebrating" -> entity instanceof Raider raider && raider.isCelebrating();
            case "q.is_dancing" -> entity instanceof Allay allay && allay.isDancing()
                || entity instanceof Piglin piglin && piglin.isDancing() || entity instanceof Parrot parrot && parrot.isPartyParrot();
            case "q.wing_flap_position" -> entity instanceof Parrot parrot ? parrot.flap : null;
            case "q.wing_flap_speed" -> entity instanceof Parrot parrot ? parrot.flapSpeed : null;
            case "q.is_laying_egg" -> entity instanceof Turtle turtle && turtle.isLayingEgg();
            case "q.is_pregnant" -> entity instanceof Turtle turtle && turtle.hasEgg();
            case "q.is_playing_dead" -> entity instanceof Axolotl axolotl && axolotl.isPlayingDead();
            case "q.is_resting" -> entity instanceof Bat bat && bat.isResting();
            case "q.is_searching" -> entity instanceof Sniffer sniffer && sniffer.isSearching();
            case "q.is_chested" -> entity instanceof AbstractChestedHorse horse && horse.hasChest();
            case "q.is_saddled" -> entity instanceof AbstractHorse horse && horse.isSaddled();
            case "q.can_power_jump" -> entity instanceof AbstractHorse horse && horse.canJump();
            case "q.is_standing" -> entity instanceof AbstractHorse horse && horse.isStanding()
                || entity instanceof PolarBear bear && bear.isStanding();
            case "q.standing_scale" -> entity instanceof PolarBear bear ? bear.getStandingAnimationScale(delta)
                : entity instanceof AbstractHorse horse ? horse.getStandAnim(delta) : 0;
            case "q.is_interested" -> entity instanceof Wolf wolf && wolf.isInterested()
                || entity instanceof Fox fox && fox.isInterested();
            case "q.is_shaking" -> entity instanceof Wolf wolf && wolf.getShakeAnim(delta) != 0;
            case "q.shake_angle" -> entity instanceof Wolf wolf ? wolf.getShakeAnim(delta) : 0;
            case "q.is_shaking_wetness" -> entity instanceof Wolf wolf && wolf.getWetShade(delta) < 1;
            case "q.head_roll_angle" -> entity instanceof Wolf wolf ? wolf.getHeadRollAngle(delta)
                : entity instanceof Fox fox ? fox.getHeadRollAngle(delta) : 0;
            case "q.tail_angle" -> entity instanceof Wolf wolf ? wolf.getTailAngle() : 0;
            case "q.is_scared" -> entity instanceof Panda panda && panda.isScared();
            case "q.is_sneezing" -> entity instanceof Panda panda && panda.isSneezing();
            case "q.sneeze_counter" -> entity instanceof Panda panda ? panda.getSneezeCounter() : 0;
            case "q.is_rolling" -> entity instanceof Panda panda && panda.isRolling();
            case "q.roll_counter" -> entity instanceof Panda panda ? panda.rollCounter : 0;
            case "q.sit_amount" -> entity instanceof Panda panda ? panda.getSitAmount(delta) : 0;
            case "q.lie_amount" -> entity instanceof Panda panda ? panda.getLieOnBackAmount(delta)
                : entity instanceof Cat cat ? cat.getLieDownAmount(delta) : 0;
            case "q.has_target" -> entity instanceof Mob mob && mob.getTarget() != null;
            case "q.target_x_rotation", "q.target_y_rotation" -> {
                if (!(entity instanceof Mob mob) || mob.getTarget() == null) yield null;
                val aim = rotation(mob.getTarget().getEyePosition(delta).subtract(entity.getEyePosition(delta)));
                yield aim.get(key.equals("q.target_x_rotation") ? 0 : 1);
            }
            case "q.is_ignited" -> entity instanceof Creeper creeper && creeper.isIgnited();
            case "q.swelling_dir" -> entity instanceof Creeper creeper ? creeper.getSwellDir() : 0;
            case "q.swell_amount" -> entity instanceof Creeper creeper ? creeper.getSwelling(delta) : 0;
            case "q.entity_biome_has_any_identifier", "q.entity_biome_has_all_tags", "q.entity_biome_has_any_tags",
                 "q.has_all_biome_tags", "q.has_any_biome_tags", "q.has_biome_tag" -> {
                if (!entity.level().hasChunkAt(entity.blockPosition())) yield null;
                val biome = entity.level().getBiome(entity.blockPosition());
                if (key.equals("q.entity_biome_has_any_identifier")) {
                    val id = biome.unwrapKey().orElse(null);
                    yield id == null ? null : biomeName(id);
                }
                yield biome.tags().map(tag -> tag.location().toString()).toList();
            }
            case "q.player_level" -> entity instanceof Player player ? player.experienceLevel : null;
            case "q.can_fly" -> entity instanceof Player player && player.getAbilities().mayfly;
            default -> entity instanceof LivingEntity actor ? living(key, actor, delta) : null;
        };
    }

    private static @NonNull String biomeName(net.minecraft.resources.@NonNull ResourceKey<?> key) {
        return key.identifier().toString();
    }

    private static @Nullable Object living(@NonNull String key, @NonNull LivingEntity actor, float delta) {
        return switch (key) {
            case "q.hurt_time" -> Math.max(0, actor.hurtTime - delta);
            case "q.base_swing_duration" -> actor.getMainHandItem().getAttackAnimation().duration();
            case "q.modified_swing_duration" -> swing(actor);
            case "q.get_animation_frame" -> {
                if (!actor.isUsingItem() || !(actor.getUseItem().getItem() instanceof net.minecraft.world.item.BowItem)) yield 0;
                int ticks = actor.getTicksUsingItem();
                yield ticks >= 18 ? 3 : ticks >= 13 ? 2 : 1;
            }
            case "q.hurt_direction" -> actor.getHurtDir();
            case "q.death_ticks" -> actor.deathTime;
            case "q.invulnerable_ticks" -> actor.getInvulnerableTime();
            case "q.model_scale" -> actor.getScale();
            case "q.modified_move_speed" -> actor.getSpeed();
            case "q.is_levitating" -> actor.hasEffect(net.minecraft.world.effect.MobEffects.LEVITATION);
            case "q.sleep_rotation" -> actor.getBedOrientation() == null ? 0 : actor.getBedOrientation().toYRot();
            case "q.swim_amount" -> actor.getSwimAmount(delta);
            case "q.is_gliding" -> actor.isFallFlying();
            case "q.is_wall_climbing" -> actor.onClimbable();
            case "q.is_baby" -> actor.isBaby();
            case "q.is_sleeping" -> actor.isSleeping();
            case "q.is_laying_down" -> actor.isSleeping() || actor instanceof Cat cat && cat.isLying()
                || actor instanceof Panda panda && panda.isOnBack();
            case "q.is_using_item" -> actor.isUsingItem();
            case "q.is_eating" -> actor.isUsingItem() && actor.getUseItem().getUseAnimation().name().equals("EAT");
            case "q.item_in_use_duration", "q.main_hand_item_use_duration" -> actor.getTicksUsingItem() / 20f;
            case "q.item_remaining_use_duration" -> Math.max(0, actor.getUseItemRemainingTicks()) / 20f;
            case "q.item_max_use_duration" -> actor.getUseItem().getUseDuration(actor) / 20f;
            case "q.main_hand_item_max_duration" -> actor.getMainHandItem().getUseDuration(actor) / 20f;
            case "q.blocking" -> actor.isBlocking();
            case "q.max_durability" -> actor.getMainHandItem().getMaxDamage();
            case "q.remaining_durability" -> actor.getMainHandItem().getMaxDamage() - actor.getMainHandItem().getDamageValue();
            case "q.is_enchanted" -> actor.getMainHandItem().isEnchanted();
            case "q.is_stackable" -> actor.getMainHandItem().isStackable();
            case "q.has_head_gear" -> !actor.getItemBySlot(EquipmentSlot.HEAD).isEmpty();
            case "v.attack_time" -> actor.getSwingAnimation(delta);
            case "q.is_item_equipped" -> List.of(!actor.getMainHandItem().isEmpty(), !actor.getOffhandItem().isEmpty());
            case "q.item_is_charged" -> List.of(CrossbowItem.isCharged(actor.getMainHandItem()), CrossbowItem.isCharged(actor.getOffhandItem()));
            case "q.all_tags", "q.any_tag" -> tags(actor.getMainHandItem());
            case "q.equipped_item_all_tags", "q.equipped_item_any_tag" -> {
                val slots = new HashMap<String, List<String>>();
                slots.put("slot.weapon.mainhand", tags(actor.getMainHandItem()));
                slots.put("slot.weapon.offhand", tags(actor.getOffhandItem()));
                for (int i = 0; i < ARMOR.length; i++) slots.put(SLOTS[i], tags(actor.getItemBySlot(ARMOR[i])));
                yield slots;
            }
            case "q.has_armor_slot", "q.armor_damage_slot", "q.armor_color_slot", "q.armor_material_slot", "q.armor_texture_slot" -> {
                val result = new ArrayList<Object>(4);
                for (val slot : ARMOR) {
                    val item = actor.getItemBySlot(slot);
                    result.add(switch (key) {
                        case "q.has_armor_slot" -> !item.isEmpty();
                        case "q.armor_damage_slot" -> item.getDamageValue();
                        case "q.armor_color_slot" -> armorColor(item);
                        default -> armorTexture(item);
                    });
                }
                yield result;
            }
            case "q.equipment_count", "q.is_item_name_any" -> {
                val items = new HashMap<String, String>();
                add(items, "slot.weapon.mainhand", actor.getMainHandItem());
                add(items, "slot.weapon.offhand", actor.getOffhandItem());
                for (int i = 0; i < ARMOR.length; i++) add(items, SLOTS[i], actor.getItemBySlot(ARMOR[i]));
                yield key.equals("q.equipment_count") ? items.size() : items;
            }
            default -> null;
        };
    }

    private static int swing(@NonNull LivingEntity actor) {
        int base = actor.getMainHandItem().getAttackAnimation().duration();
        if (net.minecraft.world.effect.MobEffectUtil.hasDigSpeed(actor))
            return Math.max(1, base - 1 - net.minecraft.world.effect.MobEffectUtil.getDigSpeedAmplification(actor));
        val fatigue = actor.getEffect(net.minecraft.world.effect.MobEffects.MINING_FATIGUE);
        return fatigue == null ? base : base + 2 * (fatigue.getAmplifier() + 1);
    }

    private static int armorColor(@NonNull ItemStack item) {
        val dye = item.get(net.minecraft.core.component.DataComponents.DYED_COLOR);
        return dye == null ? 0 : dye.rgb() & 0xffffff;
    }

    private static @Nullable String armorTexture(@NonNull ItemStack item) {
        val equipment = item.get(net.minecraft.core.component.DataComponents.EQUIPPABLE);
        return equipment == null ? null : equipment.assetId().map(id -> id.identifier().getPath()).orElse(null);
    }

    private static @NonNull List<String> tags(@NonNull ItemStack stack) {
        return stack.isEmpty() ? List.of() : stack.typeHolder().tags().map(tag -> tag.location().toString()).toList();
    }

    private static void add(@NonNull Map<String, String> items, @NonNull String slot, @NonNull ItemStack stack) {
        if (!stack.isEmpty()) items.put(slot, BuiltInRegistries.ITEM.getKey(stack.getItem()).toString());
    }
}
