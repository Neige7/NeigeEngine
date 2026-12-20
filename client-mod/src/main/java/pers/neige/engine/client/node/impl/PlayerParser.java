package pers.neige.engine.client.node.impl;

import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.AccessLevel;
import lombok.RequiredArgsConstructor;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import pers.neige.engine.client.platform.ClientAccess;
import net.minecraft.world.item.ItemStack;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Reads client-authoritative information about the local player. */
public final class PlayerParser extends NodeParser {
    public PlayerParser(@NonNull NodeResolver resolver) {
        super(resolver);
    }

    @Override
    public @NonNull String getId() {
        return "player";
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull Map<String, Object> params) {
        val key = first(context, params, "key", "property", "field");
        return value(Minecraft.getInstance().player, key);
    }

    @Override
    public @Nullable String parse(@NonNull EvaluationContext context, @NonNull List<String> params) {
        return value(Minecraft.getInstance().player, params.isEmpty() ? null : params.get(0));
    }

    public static @Nullable View currentView() {
        val player = Minecraft.getInstance().player;
        return player == null ? null : new View(player);
    }

    /** Read-only client JS binding. All player node keys are also available through get(key). */
    @RequiredArgsConstructor(access = AccessLevel.PRIVATE)
    public static final class View {
        private final @NonNull LocalPlayer player;

        public @Nullable String get(@NonNull String key) { return value(player, key); }
        public @NonNull String getPlainTextName() { return ClientAccess.name(player); }
        public @NonNull Name getName() { return new Name(player.getName().getString()); }
        public @NonNull String getStringUUID() { return player.getStringUUID(); }
        public @NonNull java.util.UUID getUUID() { return player.getUUID(); }
        public double getX() { return player.getX(); }
        public double getY() { return player.getY(); }
        public double getZ() { return player.getZ(); }
        public float getYRot() { return player.getYRot(); }
        public float getXRot() { return player.getXRot(); }
        public float getYHeadRot() { return player.getYHeadRot(); }
        public float getHealth() { return player.getHealth(); }
        public float getMaxHealth() { return player.getMaxHealth(); }
        public float getAbsorptionAmount() { return player.getAbsorptionAmount(); }
        public int getExperienceLevel() { return player.experienceLevel; }
        public int getTotalExperience() { return player.totalExperience; }
        public float getExperienceProgress() { return player.experienceProgress; }
        public boolean isAlive() { return player.isAlive(); }
        public boolean isDeadOrDying() { return player.isDeadOrDying(); }
        public boolean isSpectator() { return player.isSpectator(); }
        public boolean isCrouching() { return player.isCrouching(); }
        public boolean isSprinting() { return player.isSprinting(); }
        public boolean isSwimming() { return player.isSwimming(); }
        public boolean onGround() { return player.onGround(); }
        public boolean isInvisible() { return player.isInvisible(); }
        public boolean isPassenger() { return player.isPassenger(); }
        public boolean isUsingItem() { return player.isUsingItem(); }
        public boolean hasContainerOpen() { return player.hasContainerOpen(); }
    }

    public record Name(@NonNull String text) {
        public @NonNull String getString() { return text; }
        @Override public @NonNull String toString() { return text; }
    }

    private static @Nullable String value(@Nullable LocalPlayer player, @Nullable String rawKey) {
        if (player == null || rawKey == null || rawKey.isBlank()) return null;
        val key = normalize(rawKey);
        return switch (key) {
            case "name", "username", "plain-name" -> ClientAccess.name(player);
            case "display-name" -> player.getName().getString();
            case "uuid" -> player.getStringUUID();
            case "x" -> Double.toString(player.getX());
            case "y" -> Double.toString(player.getY());
            case "z" -> Double.toString(player.getZ());
            case "position" -> player.getX() + "," + player.getY() + "," + player.getZ();
            case "yaw" -> Float.toString(player.getYRot());
            case "pitch" -> Float.toString(player.getXRot());
            case "head-yaw" -> Float.toString(player.getYHeadRot());
            case "health" -> Float.toString(player.getHealth());
            case "max-health" -> Float.toString(player.getMaxHealth());
            case "absorption" -> Float.toString(player.getAbsorptionAmount());
            case "food", "food-level", "hunger" -> Integer.toString(player.getFoodData().getFoodLevel());
            case "saturation", "saturation-level" -> Float.toString(player.getFoodData().getSaturationLevel());
            case "experience-level", "level", "exp-level" -> Integer.toString(player.experienceLevel);
            case "experience", "total-experience", "total-exp" -> Integer.toString(player.totalExperience);
            case "experience-progress", "exp-progress" -> Float.toString(player.experienceProgress);
            case "game-mode", "gamemode" -> ClientAccess.mode(player);
            case "dimension", "world" -> ClientAccess.dimension(player);
            case "flying" -> Boolean.toString(player.getAbilities().flying);
            case "can-fly", "may-fly" -> Boolean.toString(player.getAbilities().mayfly);
            case "creative", "instabuild" -> Boolean.toString(player.getAbilities().instabuild);
            case "spectator" -> Boolean.toString(player.isSpectator());
            case "sneaking", "crouching" -> Boolean.toString(player.isCrouching());
            case "sprinting" -> Boolean.toString(player.isSprinting());
            case "swimming" -> Boolean.toString(player.isSwimming());
            case "alive" -> Boolean.toString(player.isAlive());
            case "dead", "dead-or-dying" -> Boolean.toString(player.isDeadOrDying());
            case "on-ground", "on-grounded" -> Boolean.toString(player.onGround());
            case "invisible" -> Boolean.toString(player.isInvisible());
            case "passenger" -> Boolean.toString(player.isPassenger());
            case "vehicle" -> player.getVehicle() == null ? "" : player.getVehicle().getStringUUID();
            case "using-item" -> Boolean.toString(player.isUsingItem());
            case "container-open", "has-container-open" -> Boolean.toString(player.hasContainerOpen());
            case "selected-slot", "hotbar-slot" -> Integer.toString(ClientAccess.selected(player));
            case "main-hand" -> itemId(player.getMainHandItem());
            case "off-hand" -> itemId(player.getOffhandItem());
            default -> null;
        };
    }

    private @Nullable String first(@NonNull EvaluationContext context, @NonNull Map<String, Object> params,
                                   @NonNull String... keys) {
        for (val key : keys) {
            if (params.containsKey(key)) return getParsedValue(context, params, key);
        }
        return null;
    }

    private static @NonNull String normalize(@NonNull String value) {
        return value.trim().toLowerCase(Locale.ROOT).replace('_', '-');
    }

    private static @NonNull String itemId(@Nullable ItemStack stack) {
        if (stack == null || stack.isEmpty()) return "minecraft:air";
        val id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem());
        return id == null ? "minecraft:air" : id.toString();
    }
}
