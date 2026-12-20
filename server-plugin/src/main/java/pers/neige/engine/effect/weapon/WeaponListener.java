package pers.neige.engine.effect.weapon;

import lombok.NonNull;
import lombok.RequiredArgsConstructor;
import org.bukkit.entity.Player;
import org.bukkit.event.Event;
import org.bukkit.event.EventHandler;
import org.bukkit.event.EventPriority;
import org.bukkit.event.Listener;
import org.bukkit.event.entity.EntityDamageByEntityEvent;
import org.bukkit.event.entity.EntityDamageEvent.DamageCause;
import org.bukkit.event.entity.PlayerDeathEvent;
import org.bukkit.event.player.PlayerChangedWorldEvent;
import org.bukkit.event.player.PlayerInteractEvent;
import org.bukkit.event.player.PlayerItemHeldEvent;
import org.bukkit.event.player.PlayerSwapHandItemsEvent;
import org.bukkit.inventory.EquipmentSlot;
import pers.neige.engine.effect.EffectManager;

@RequiredArgsConstructor
public final class WeaponListener implements Listener {
    private final @NonNull EffectManager manager;

    @EventHandler(priority = EventPriority.MONITOR)
    public void interact(@NonNull PlayerInteractEvent event) {
        // Bukkit can deny block use on an air click. Only accept the main-hand item interaction.
        if (event.getHand() != EquipmentSlot.HAND || event.useItemInHand() == Event.Result.DENY) return;
        switch (event.getAction()) {
            case LEFT_CLICK_AIR -> manager.weaponClick(event.getPlayer(), "left");
            case LEFT_CLICK_BLOCK -> {
                if (event.useInteractedBlock() != Event.Result.DENY) manager.weaponClick(event.getPlayer(), "left");
            }
            case RIGHT_CLICK_AIR, RIGHT_CLICK_BLOCK -> manager.weaponClick(event.getPlayer(), "right");
            default -> {}
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void hit(@NonNull EntityDamageByEntityEvent event) {
        if (event.getCause() == DamageCause.ENTITY_ATTACK && event.getDamager() instanceof Player player) {
            manager.weaponClick(player, "left");
        }
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void select(@NonNull PlayerItemHeldEvent event) {
        manager.interruptWeapon(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void swap(@NonNull PlayerSwapHandItemsEvent event) {
        manager.interruptWeapon(event.getPlayer());
    }

    @EventHandler(priority = EventPriority.MONITOR, ignoreCancelled = true)
    public void death(@NonNull PlayerDeathEvent event) {
        manager.interruptWeapon(event.getEntity());
    }

    @EventHandler(priority = EventPriority.MONITOR)
    public void world(@NonNull PlayerChangedWorldEvent event) {
        manager.interruptWeapon(event.getPlayer());
    }
}
