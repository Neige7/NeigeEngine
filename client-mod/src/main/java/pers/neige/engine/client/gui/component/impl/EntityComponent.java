package pers.neige.engine.client.gui.component.impl;

import java.util.Locale;
import java.util.UUID;
import com.google.gson.JsonObject;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.EntitySpawnReason;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ScriptRuntime;
import pers.neige.engine.client.gui.component.GuiBounds;
import pers.neige.engine.client.gui.component.GuiComponent;
import pers.neige.engine.client.gui.component.GuiComponentContext;
import lombok.NonNull;
import lombok.val;
import org.jetbrains.annotations.Nullable;

/** Renders the local player, another visible player, or a client-created entity preview. */
public final class EntityComponent extends GuiComponent {
    public EntityComponent(@NonNull JsonObject object, @NonNull ScriptRuntime runtime,
                           @NonNull ActionManager actions) {
        super(object, runtime, actions);
    }

    @Override
    public void render(@NonNull GuiComponentContext context, @NonNull GuiGraphicsExtractor graphics,
                       @NonNull GuiBounds bounds,
                       int mouseX, int mouseY) {
        val entity = resolveEntity(context);
        if (entity == null) {
            graphics.fill(bounds.x(), bounds.y(), bounds.x() + Math.max(1, bounds.width()),
                bounds.y() + Math.max(1, bounds.height()), context.applyAlpha(this, 0x55333333));
            return;
        }
        val width = Math.max(30, bounds.width());
        val height = Math.max(60, bounds.height());
        val centerX = bounds.x() + width / 2;
        val centerY = bounds.y() + height / 2;
        val targetX = followMouse(context) && mouseX >= 0 ? mouseX : centerX;
        val targetY = followMouse(context) && mouseY >= 0 ? mouseY : centerY;
        entity.setYRot(entityYaw(context));
        entity.setXRot(entityPitch(context));
        entity.setYHeadRot(entity.getYRot());
        InventoryScreen.extractEntityInInventoryFollowsMouse(graphics, bounds.x(), bounds.y(),
            bounds.x() + width, bounds.y() + height,
            Math.max(1, entityScale(context)), targetX, targetY, 0.0F, entity);
        val name = displayName(context);
        if (!hideName(context) && !name.isBlank()) {
            graphics.centeredText(context.fontRenderer(), Component.literal(name), centerX, bounds.y() - 10,
                context.applyAlpha(this, 0xFFFFFFFF));
        }
    }

    @Override
    public boolean isInteractive() {
        return true;
    }

    private @Nullable LivingEntity resolveEntity(@NonNull GuiComponentContext context) {
        val client = Minecraft.getInstance();
        if (client.level == null) return null;
        val value = entity(context).trim();
        val playerName = entityPlayer(context).trim();
        if (!playerName.isEmpty()) return findPlayer(client, playerName);
        val lower = value.toLowerCase(Locale.ROOT);
        if (lower.equals("self") || lower.equals("owner") || lower.equals("player")) return client.player;
        if (lower.startsWith("player:")) return findPlayer(client, value.substring("player:".length()));
        try {
            UUID uuid = UUID.fromString(value);
            for (AbstractClientPlayer player : client.level.players()) {
                if (uuid.equals(player.getUUID())) return player;
            }
        } catch (IllegalArgumentException ignored) {
            // The value can be an entity type identifier instead of a player UUID.
        }
        String typeId = value.isEmpty() ? entityType(context) : value;
        try {
            val type = BuiltInRegistries.ENTITY_TYPE.getValue(Identifier.parse(typeId));
            val created = type == null ? null : type.create(client.level, EntitySpawnReason.COMMAND);
            return created instanceof LivingEntity living ? living : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private @Nullable AbstractClientPlayer findPlayer(@NonNull Minecraft client, @NonNull String name) {
        for (AbstractClientPlayer player : client.level.players()) {
            if (player.getName().getString().equalsIgnoreCase(name)
                || player.getPlainTextName().equalsIgnoreCase(name)) return player;
        }
        val local = client.player;
        return local != null && local.getName().getString().equalsIgnoreCase(name) ? local : null;
    }
}
