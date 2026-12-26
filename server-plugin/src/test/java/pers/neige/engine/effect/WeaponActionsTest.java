package pers.neige.engine.effect;

import static org.junit.jupiter.api.Assertions.*;

import java.util.UUID;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.network.WeaponActionCommand;

class WeaponActionsTest {
    @Test
    void requiresTheSameWorldAndThreeDimensionalRadius() {
        val world = UUID.randomUUID();
        val origin = new EffectManager.WeaponOrigin("owner", world, -20, 64, 800);
        assertTrue(origin.includes(world, -20, 64, 800));
        assertTrue(origin.includes(world, 108, 64, 800));
        assertTrue(origin.includes(world, -20, -64, 800));
        assertFalse(origin.includes(world, 108, 64, 800.1));
        assertFalse(origin.includes(world, -20, 193, 800));
        assertFalse(origin.includes(world, -20, 64, 671));
        assertFalse(origin.includes(world, Double.NaN, 64, 800));
        assertFalse(origin.includes(UUID.randomUUID(), -20, 64, 800));
    }

    @Test
    void onlyDispatchedChargesCanBeCancelledInTheirOriginalSession() {
        val shooter = UUID.randomUUID();
        val origin = new EffectManager.WeaponOrigin("owner", UUID.randomUUID(), 0, 0, 0);
        val draw = new WeaponActionCommand(shooter, 1, "charge", "main", "minecraft:bow");
        val stop = new WeaponActionCommand(shooter, 2, "cancel", "main", "minecraft:bow");
        val charge = new EffectManager.WeaponBroadcast(draw, origin, null);
        val cancel = new EffectManager.WeaponBroadcast(stop, null, null);
        val outside = new EffectManager.WeaponTicket("viewer");
        assertNull(charge.select("viewer", false, null, outside));
        assertNull(cancel.select("viewer", false, outside, null));
        val failed = new EffectManager.WeaponTicket("viewer");
        assertSame(draw, charge.select("viewer", true, null, failed));
        assertNull(cancel.select("viewer", false, failed, null));
        val queued = new EffectManager.WeaponTicket("viewer");
        assertNull(cancel.select("viewer", false, queued, null));
        assertNull(charge.select("viewer", true, null, queued));
        val sent = new EffectManager.WeaponTicket("viewer");
        assertNull(charge.select("new-session", true, null, sent));
        assertSame(draw, charge.select("viewer", true, null, sent));
        sent.sent = true;
        assertNull(cancel.select("new-session", false, sent, null));
        assertSame(stop, cancel.select("viewer", false, sent, null));
        assertNull(cancel.select("viewer", false, sent, null));
    }

    @Test
    void releaseAndReplacementRetireOnlyThePreviousAudience() {
        val shooter = UUID.randomUUID();
        val viewer = UUID.randomUUID();
        val origin = new EffectManager.WeaponOrigin("owner", UUID.randomUUID(), 0, 0, 0);
        val old = new EffectManager.WeaponCharge(new WeaponActionCommand(shooter, 1, "charge", "main", "minecraft:bow"));
        val next = new EffectManager.WeaponCharge(new WeaponActionCommand(shooter, 2, "charge", "off", "minecraft:bow"));
        val stop = new WeaponActionCommand(shooter, 3, "cancel", "main", "minecraft:bow");
        val state = new EffectManager.WeaponState();
        assertNull(state.replaceCharge(old));
        val before = new EffectManager.WeaponTicket("viewer");
        before.sent = true;
        old.audience.put(viewer, before);
        val previous = state.replaceCharge(next);
        val after = new EffectManager.WeaponTicket("viewer");
        next.audience.put(viewer, after);
        val replace = new EffectManager.WeaponBroadcast(next.action, origin, stop);
        assertSame(next.action, replace.select("viewer", true, previous.audience.remove(viewer), after));
        after.sent = true;
        previous.audience.clear();
        assertFalse(before.finish("viewer"));
        val current = state.replaceCharge(null);
        assertSame(after, current.audience.remove(viewer));
        assertNull(state.replaceCharge(null));

        val shot = new WeaponActionCommand(shooter, 4, "release", "off", "minecraft:bow", UUID.randomUUID());
        val cancelOff = new WeaponActionCommand(shooter, 5, "cancel", "off", "minecraft:bow");
        val release = new EffectManager.WeaponBroadcast(shot, origin, cancelOff);
        assertSame(cancelOff, release.select("viewer", false, after, null));
        assertNull(release.select("viewer", false, new EffectManager.WeaponTicket("viewer"), null));
        assertSame(shot, release.select("viewer", true, null, null));
        val kept = new EffectManager.WeaponTicket("viewer");
        kept.sent = true;
        assertSame(shot, release.select("viewer", true, kept, null));
        assertFalse(kept.finish("viewer"));
    }

    @Test
    void confirmsOnlyTheMatchingSpawnAtTheTimeOfRelease() {
        val state = new EffectManager.WeaponState();
        val shot = new EffectManager.WeaponShot(UUID.randomUUID(), "off", "minecraft:bow", 80);
        assertNull(state.confirm(shot.projectile(), 80));
        state.prepare(shot);
        assertNull(state.confirm(UUID.randomUUID(), 80));
        assertSame(shot, state.confirm(shot.projectile(), 80));
        assertNull(state.confirm(shot.projectile(), 80));
        val cancelled = new EffectManager.WeaponShot(UUID.randomUUID(), "main", "minecraft:bow", 81);
        state.prepare(cancelled);
        assertNull(state.confirm(cancelled.projectile(), 82));
    }

    @Test
    void multipleProjectilesFromOneCrossbowReleaseProduceOnlyOneAction() {
        val state = new EffectManager.WeaponState();
        for (int i = 0; i < 3; i++) {
            val shot = new EffectManager.WeaponShot(UUID.randomUUID(), "main", "minecraft:crossbow", 100);
            state.prepare(shot);
            assertEquals(i == 0 ? shot : null, state.confirm(shot.projectile(), 100));
        }
        val off = new EffectManager.WeaponShot(UUID.randomUUID(), "off", "minecraft:crossbow", 100);
        state.prepare(off);
        assertSame(off, state.confirm(off.projectile(), 100));
        val later = new EffectManager.WeaponShot(UUID.randomUUID(), "off", "minecraft:crossbow", 101);
        state.prepare(later);
        assertSame(later, state.confirm(later.projectile(), 101));
    }
}
