package pers.neige.engine.client.effect.world;

import com.google.gson.JsonArray;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
import org.jetbrains.annotations.Nullable;

/** One tick snapshot per actor. Names are resolved only when reading a controller or describing it. */
final class PlayerSignals {
    private static final String[] NAMES = new String[Long.SIZE];
    private static int count;

    static final long MOVING = bit("moving"), FORWARD = bit("forward"), BACKWARD = bit("backward"),
        LEFT = bit("left"), RIGHT = bit("right"), TURN_LEFT = bit("turn_left"), TURN_RIGHT = bit("turn_right"),
        SPRINT = bit("sprint"), SNEAK = bit("sneak"), GROUND = bit("ground"), AIR = bit("air"),
        RISE = bit("rise"), DESCEND = bit("descend"), JUMP = bit("jump"), FALL = bit("fall"), LAND = bit("land"),
        CLIMB = bit("climb"), RIDE = bit("ride"), FLY = bit("fly"), CAN_FLY = bit("can_fly"), GLIDE = bit("glide"),
        SWIM = bit("swim"), WATER = bit("water"), LAVA = bit("lava"), SLEEP = bit("sleep"),
        HURT = bit("hurt"), ATTACK = bit("attack"), USING = bit("using"), AIMING = bit("aiming"),
        BLOCKING = bit("blocking"), HELMET = bit("helmet"), CHESTPLATE = bit("chestplate"),
        LEGGINGS = bit("leggings"), BOOTS = bit("boots"), MAIN_HAND = bit("main_hand"), OFF_HAND = bit("off_hand"),
        LEFT_HANDED = bit("left_handed"), LEFT_HAND = bit("left_hand"), RIGHT_HAND = bit("right_hand"),
        USE_LEFT = bit("use_left"), USE_RIGHT = bit("use_right"), ATTACK_LEFT = bit("attack_left"),
        ATTACK_RIGHT = bit("attack_right"), BOW = bit("bow"), CROSSBOW = bit("crossbow"),
        SWORD = bit("sword"), SHIELD = bit("shield");

    private static long bit(String name) {
        int index = count++;
        NAMES[index] = name;
        return 1L << index;
    }

    static long flag(String name) {
        for (int i = 0; i < count; i++) if (NAMES[i].equals(name)) return 1L << i;
        throw new IllegalArgumentException("Unknown player signal " + name);
    }

    static JsonArray describe(long bits) {
        var result = new JsonArray();
        for (int i = 0; i < count; i++) if ((bits & 1L << i) != 0) result.add(NAMES[i]);
        return result;
    }

    private final ActorStates transitions = new ActorStates();
    private long previous;
    private double lastX, lastY, lastZ;
    private float lastYaw;

    void reset() {
        transitions.reset();
        previous = 0;
    }

    record Flight(boolean flying, boolean canFly) {
        long flags() { return (flying ? FLY : 0L) | (canFly ? CAN_FLY : 0L); }
    }

    long capture(LivingEntity living, boolean attack, @Nullable Flight remote) {
        int id = living.getId(), tick = living.tickCount;
        if (transitions.sampled(id, tick)) return previous;
        if (!living.isAlive()) {
            reset();
            return 0;
        }
        long bits = armor(!living.getItemBySlot(EquipmentSlot.HEAD).isEmpty(),
            !living.getItemBySlot(EquipmentSlot.CHEST).isEmpty(), !living.getItemBySlot(EquipmentSlot.LEGS).isEmpty(),
            !living.getItemBySlot(EquipmentSlot.FEET).isEmpty());
        boolean using = living.isUsingItem();
        bits |= hands(held(living.getMainHandItem(), MAIN_HAND), held(living.getOffhandItem(), OFF_HAND),
            living.getMainArm() == HumanoidArm.LEFT, using, using && living.getUsedItemHand() == InteractionHand.OFF_HAND,
            attack, attack && living.getCurrentSwing().hand() == InteractionHand.OFF_HAND);
        if (remote != null) bits |= remote.flags();
        else if (living instanceof Player player) {
            var abilities = player.getAbilities();
            if (abilities.flying) bits |= FLY;
            if (abilities.mayfly) bits |= CAN_FLY;
        }
        if (living.onGround()) bits |= GROUND;
        if (living.onClimbable()) bits |= CLIMB;
        if (living.isPassenger()) bits |= RIDE;
        if (living.isFallFlying()) bits |= GLIDE;
        if (living.isSwimming()) bits |= SWIM;
        if (living.isInWater()) bits |= WATER;
        if (living.isInLava()) bits |= LAVA;
        if (living.isSleeping()) bits |= SLEEP;
        if (living.isSprinting()) bits |= SPRINT;
        if (living.isCrouching()) bits |= SNEAK;
        if (living.hurtTime > 0) bits |= HURT;
        if (living.isBlocking()) bits |= BLOCKING;
        return sample(id, tick, living.getX(), living.getY(), living.getZ(), living.getYRot(), bits);
    }

    private static long held(ItemStack stack, long slot) {
        if (stack.isEmpty()) return 0;
        var item = stack.getItem();
        if (item instanceof BowItem) return slot | BOW;
        if (item instanceof CrossbowItem) return slot | CROSSBOW;
        if (item instanceof ShieldItem) return slot | SHIELD;
        return stack.is(ItemTags.SWORDS) ? slot | SWORD : slot;
    }

    static long armor(boolean head, boolean chest, boolean legs, boolean feet) {
        return (head ? HELMET : 0) | (chest ? CHESTPLATE : 0) | (legs ? LEGGINGS : 0) | (feet ? BOOTS : 0);
    }

    static long hands(long main, long off, boolean leftHanded, boolean using, boolean useOff,
                      boolean attack, boolean attackOff) {
        long bits = main | off;
        if (leftHanded) bits |= LEFT_HANDED;
        if (main != 0) bits |= leftHanded ? LEFT_HAND : RIGHT_HAND;
        if (off != 0) bits |= leftHanded ? RIGHT_HAND : LEFT_HAND;
        if (using) {
            bits |= USING | (leftHanded != useOff ? USE_LEFT : USE_RIGHT);
            if (((useOff ? off : main) & (BOW | CROSSBOW)) != 0) bits |= AIMING;
        }
        if (attack) bits |= ATTACK | (leftHanded != attackOff ? ATTACK_LEFT : ATTACK_RIGHT);
        return bits;
    }

    long sample(int id, int tick, double x, double y, double z, float yaw, long bits) {
        if (transitions.sampled(id, tick)) return previous;
        ActorStates.Surface surface;
        if ((bits & (RIDE | FLY | GLIDE | SWIM | WATER | LAVA | SLEEP)) != 0) {
            bits &= ~(GROUND | CLIMB);
            surface = ActorStates.Surface.BLOCKED;
        } else if ((bits & CLIMB) != 0) {
            bits &= ~GROUND;
            surface = ActorStates.Surface.CLIMB;
        } else if ((bits & GROUND) != 0) surface = ActorStates.Surface.GROUND;
        else {
            bits |= AIR;
            surface = ActorStates.Surface.AIR;
        }
        if (!Double.isFinite(x) || !Double.isFinite(y) || !Double.isFinite(z) || !Float.isFinite(yaw)) {
            reset();
            return bits;
        }
        double dx = x - lastX, dy = y - lastY, dz = z - lastZ;
        // Discontinuous ticks, teleports and changes of seat must not manufacture a takeoff or landing.
        if (!transitions.sampled(id, tick - 1) || dx * dx + dy * dy + dz * dz > 64
                || ((previous ^ bits) & (RIDE | SLEEP)) != 0) {
            transitions.reset();
        } else if ((bits & SLEEP) == 0) {
            bits |= heading(dx, dz, yaw);
            if (dy > .001) bits |= RISE;
            else if (dy < -.001) bits |= DESCEND;
            double turn = ((double) yaw - lastYaw) % 360;
            if (turn > 180) turn -= 360;
            if (turn < -180) turn += 360;
            if (turn >= 1) bits |= TURN_RIGHT;
            else if (turn <= -1) bits |= TURN_LEFT;
        }
        transitions.sample(id, tick, surface, y, 0, 0);
        bits |= switch (transitions.motion()) {
            case "jump" -> JUMP;
            case "fall" -> FALL;
            case "land" -> LAND;
            default -> 0;
        };
        lastX = x;
        lastY = y;
        lastZ = z;
        lastYaw = yaw;
        previous = bits;
        return bits;
    }

    private static long heading(double dx, double dz, float yaw) {
        if (dx * dx + dz * dz <= .00001) return 0;
        // Facing +Z at yaw zero, +X is the actor's left. Positive yaw turns to the right.
        double angle = Math.toRadians(yaw);
        double sin = Math.sin(angle), cos = Math.cos(angle);
        double forward = dz * cos - dx * sin, left = dx * cos + dz * sin;
        if (Math.abs(left) > Math.abs(forward)) return MOVING | (left > 0 ? LEFT : RIGHT);
        return MOVING | (forward > 0 ? FORWARD : BACKWARD);
    }
}
