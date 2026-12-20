package pers.neige.engine.client.entity;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import lombok.val;
import net.minecraft.ChatFormatting;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.MobCategory;
import org.jetbrains.annotations.Nullable;
import pers.neige.engine.common.entity.EntityView;
import pers.neige.engine.item.ComponentText;

/** Share one view across the rules for a single target, never across selection passes. */
@RequiredArgsConstructor
public final class ClientEntityView implements EntityView {
    private final @NonNull EntityView source;
    private @Nullable String name, coloredName, plainName, type, category;
    private boolean hostile, readHostile, readHealth, readMaxHealth;
    private double health, maxHealth;

    public static @NonNull ClientEntityView of(@NonNull Mob mob) {
        return new ClientEntityView(new MobSource(mob));
    }

    @Override public @NonNull String name() {
        if (name == null) name = source.name();
        return name;
    }

    @Override public @NonNull String name(boolean ignoreColor) {
        if (ignoreColor) {
            if (plainName == null) plainName = source.name(true);
            return plainName;
        }
        if (coloredName == null) coloredName = source.name(false);
        return coloredName;
    }

    @Override public @NonNull String entityType() {
        if (type == null) type = source.entityType();
        return type;
    }

    @Override public boolean hostile() {
        if (!readHostile) {
            hostile = source.hostile();
            readHostile = true;
        }
        return hostile;
    }

    @Override public @NonNull String category() {
        if (category == null) category = source.category();
        return category;
    }

    @Override public double health() {
        if (!readHealth) {
            health = source.health();
            readHealth = true;
        }
        return health;
    }

    @Override public double maxHealth() {
        if (!readMaxHealth) {
            maxHealth = source.maxHealth();
            readMaxHealth = true;
        }
        return maxHealth;
    }

    @RequiredArgsConstructor
    private static final class MobSource implements EntityView {
        private final @NonNull Mob mob;
        private @Nullable EntityType<?> type;
        private @Nullable MobCategory category;
        private @Nullable Component name;

        private @NonNull EntityType<?> type() {
            if (type == null) type = mob.getType();
            return type;
        }

        private @NonNull MobCategory mobCategory() {
            if (category == null) category = type().getCategory();
            return category;
        }

        private @NonNull Component component() {
            if (name == null) name = mob.getName();
            return name;
        }

        @Override public @NonNull String name() { return ChatFormatting.stripFormatting(component().getString()); }
        @Override public @NonNull String name(boolean ignoreColor) {
            val text = ComponentText.render(component(), ignoreColor);
            return ignoreColor && text.indexOf('§') >= 0 ? ChatFormatting.stripFormatting(text) : text;
        }
        @Override public @NonNull String entityType() { return BuiltInRegistries.ENTITY_TYPE.getKey(type()).toString(); }
        @Override public boolean hostile() { return mobCategory() == MobCategory.MONSTER; }
        @Override public @NonNull String category() { return mobCategory().getSerializedName(); }
        @Override public double health() { return mob.getHealth(); }
        @Override public double maxHealth() { return mob.getMaxHealth(); }
    }
}
