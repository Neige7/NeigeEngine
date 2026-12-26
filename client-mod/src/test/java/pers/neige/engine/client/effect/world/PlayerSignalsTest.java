package pers.neige.engine.client.effect.world;

import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.client.effect.world.PlayerSignals.*;

import org.junit.jupiter.api.Test;

class PlayerSignalsTest {
    @Test void remoteFlightClearsAirbornePulsesAndKeepsPermissionSeparate() {
        var signals = new PlayerSignals();
        var permitted = new PlayerSignals.Flight(false, true);
        var active = new PlayerSignals.Flight(true, true);
        var stopped = new PlayerSignals.Flight(false, false);
        assertEquals(CAN_FLY, permitted.flags());
        assertEquals(FLY, new PlayerSignals.Flight(true, false).flags());
        signals.sample(1, 0, 0, 64, 0, 0, GROUND | permitted.flags());
        long first = signals.sample(1, 1, 0, 65, 0, 0, active.flags());
        assertEquals(FLY | CAN_FLY | RISE, first);
        long last = signals.sample(1, 2, 0, 64, 0, 0, GROUND | stopped.flags());
        assertEquals(GROUND | DESCEND, last);
    }

    @Test void diagnosticsRoundTripUniqueStrictNamesIncludingHighBits() {
        long seen = 0;
        for (var entry : describe(-1L)) {
            String name = entry.getAsString();
            assertTrue(name.matches("[a-z]+(_[a-z]+)*"));
            long bit = flag(name);
            assertEquals(1, Long.bitCount(bit));
            assertEquals(0, seen & bit);
            assertEquals(name, describe(bit).get(0).getAsString());
            seen |= bit;
        }
        assertEquals(47, Long.bitCount(seen));
        assertEquals(0, describe(0).size());
        assertEquals(TURN_LEFT | ATTACK_RIGHT | SWORD, flag("turn_left") | flag("attack_right") | flag("sword"));
        for (String invalid : new String[]{null, "", "MOVING", " Moving", "moving ", "turn-left", "unlisted"}) {
            assertThrows(IllegalArgumentException.class, () -> flag(invalid));
        }
    }

    @Test void displacementUsesCurrentYawEvenOnTheTickOfAHalfTurn() {
        var state = new PlayerSignals();
        assertEquals(GROUND, state.sample(1, 0, 0, 0, 0, 0, GROUND));
        assertEquals(GROUND | MOVING | FORWARD, state.sample(1, 1, 0, 0, .2, 0, GROUND));
        assertEquals(GROUND | MOVING | BACKWARD | TURN_RIGHT, state.sample(1, 2, 0, 0, .4, 180, GROUND));
        assertEquals(GROUND | MOVING | RIGHT, state.sample(1, 3, .2, 0, .4, 180, GROUND));
        assertEquals(GROUND | MOVING | LEFT, state.sample(1, 4, 0, 0, .4, 180, GROUND));
        assertEquals(GROUND | MOVING | RIGHT | TURN_LEFT, state.sample(1, 5, 0, 0, .2, 90, GROUND));
        assertEquals(GROUND | MOVING | FORWARD, state.sample(1, 6, -.2, 0, .2, 90, GROUND));
        assertEquals(GROUND | MOVING | LEFT, state.sample(1, 7, -.2, 0, .4, 90, GROUND));
        assertEquals(GROUND | MOVING | FORWARD | TURN_LEFT, state.sample(1, 8, 0, 0, .4, -90, GROUND));
    }

    @Test void wrappedTurnsAndSmallJitterDoNotReverseTheDirection() {
        var state = new PlayerSignals();
        state.sample(1, 0, 0, 0, 0, 179, GROUND);
        assertEquals(GROUND | TURN_RIGHT, state.sample(1, 1, .001, 0, -.001, -179, GROUND));
        assertEquals(GROUND | TURN_LEFT, state.sample(1, 2, 0, 0, 0, 179, GROUND));
        assertEquals(GROUND, state.sample(1, 3, 0, 0, 0, 539, GROUND));
        assertEquals(GROUND | SNEAK, state.sample(1, 4, 0, 0, 0, 539.5f, GROUND | SNEAK));
        assertEquals(GROUND | SPRINT | MOVING | FORWARD, state.sample(1, 5, .01, 0, -.2, 540, GROUND | SPRINT));
    }

    @Test void jumpFallAndLandingShareTheDelayedRemoteTakeoffAndPulseTiming() {
        var state = new PlayerSignals();
        state.sample(1, 0, 0, 10, 0, 0, GROUND);
        assertEquals(AIR, state.sample(1, 1, 0, 10, 0, 0, 0));
        assertEquals(AIR | JUMP | RISE, state.sample(1, 2, 0, 10.4, 0, 0, 0));
        assertEquals(AIR | JUMP | RISE, state.sample(1, 2, 9, 0, 0, 180, GROUND | HURT));
        assertEquals(AIR | FALL | DESCEND, state.sample(1, 3, 0, 10.1, 0, 0, 0));
        assertEquals(AIR | FALL, state.sample(1, 4, 0, 10.1, 0, 0, 0));
        assertEquals(GROUND | LAND | DESCEND, state.sample(1, 5, 0, 10, 0, 0, GROUND));
        for (int tick = 6; tick < 11; tick++) {
            assertEquals(GROUND | LAND, state.sample(1, tick, 0, 10, 0, 0, GROUND));
        }
        assertEquals(GROUND, state.sample(1, 11, 0, 10, 0, 0, GROUND));
    }

    @Test void climbingAndChangingSeatsNeverManufactureJumpOrLanding() {
        var state = new PlayerSignals();
        state.sample(1, 0, 0, 0, 0, 0, GROUND);
        assertEquals(CLIMB | RISE, state.sample(1, 1, 0, .2, 0, 0, CLIMB | GROUND));
        assertEquals(CLIMB, state.sample(1, 2, 0, .2, 0, 0, CLIMB));
        assertEquals(CLIMB | DESCEND, state.sample(1, 3, 0, .1, 0, 0, CLIMB));
        assertEquals(RIDE, state.sample(1, 4, 1, 2, 0, 90, RIDE | CLIMB));
        assertEquals(RIDE | MOVING | FORWARD, state.sample(1, 5, .7, 2, 0, 90, RIDE));
        assertEquals(GROUND, state.sample(1, 6, 0, 0, 0, 0, GROUND));
        assertEquals(SLEEP, state.sample(1, 7, 1, 0, 1, 180, SLEEP | GROUND));
        assertEquals(GROUND, state.sample(1, 8, 0, 0, 0, 0, GROUND));
    }

    @Test void permissionAloneDoesNotBlockNormalFlightlessMotion() {
        var state = new PlayerSignals();
        state.sample(1, 0, 0, 0, 0, 0, CAN_FLY | GROUND);
        assertEquals(CAN_FLY | AIR | JUMP | RISE, state.sample(1, 1, 0, .4, 0, 0, CAN_FLY));
        assertEquals(CAN_FLY | FLY | RISE, state.sample(1, 2, 0, .8, 0, 0, CAN_FLY | FLY));
        assertEquals(GLIDE | DESCEND, state.sample(1, 3, 0, .6, 0, 0, GLIDE));
        assertEquals(WATER | SWIM | DESCEND, state.sample(1, 4, 0, .2, 0, 0, WATER | SWIM));
        assertEquals(WATER, state.sample(1, 5, 0, .2, 0, 0, WATER | GROUND));
        assertEquals(LAVA, state.sample(1, 6, 0, .2, 0, 0, LAVA));
        assertEquals(GROUND, state.sample(1, 7, 0, .2, 0, 0, GROUND));
    }

    @Test void discontinuitiesDiscardOnlyTheMotionHistory() {
        var state = new PlayerSignals();
        state.sample(1, 0, 0, 0, 0, 0, GROUND);
        assertEquals(AIR | HURT, state.sample(1, 1, 40, 4, 60, 170, HURT));
        assertEquals(AIR | FALL | DESCEND, state.sample(1, 2, 40, 3, 60, 170, 0));
        assertEquals(GROUND | HELMET, state.sample(1, 3, 40, -6, 60, 0, GROUND | HELMET));
        assertEquals(AIR, state.sample(1, 5, 40, -5, 60, 90, 0));
        assertEquals(GROUND, state.sample(2, 5, 41, -6, 60, 0, GROUND));
        assertEquals(AIR, state.sample(2, 4, 42, -4, 60, -45, 0));
        state.reset();
        assertEquals(GROUND, state.sample(2, 4, 43, -5, 60, 90, GROUND));
        assertEquals(AIR, state.sample(2, 5, Double.NaN, -4, 60, 0, 0));
        assertEquals(GROUND, state.sample(2, 6, 43, -5, 60, 90, GROUND));
    }

    @Test void equipmentSlotsAndPhysicalHandsAreIndependentOfThePreferredArm() {
        assertEquals(HELMET | LEGGINGS, armor(true, false, true, false));
        assertEquals(CHESTPLATE | BOOTS, armor(false, true, false, true));
        assertEquals(0, armor(false, false, false, false));
        assertEquals(ATTACK | ATTACK_RIGHT, hands(0, 0, false, false, false, true, false));
        assertEquals(LEFT_HANDED | MAIN_HAND | LEFT_HAND | SWORD | ATTACK | ATTACK_LEFT,
            hands(MAIN_HAND | SWORD, 0, true, false, false, true, false));
        assertEquals(LEFT_HANDED | OFF_HAND | RIGHT_HAND | SHIELD | USING | USE_RIGHT,
            hands(0, OFF_HAND | SHIELD, true, true, true, false, false));
        assertEquals(MAIN_HAND | OFF_HAND | LEFT_HAND | RIGHT_HAND | SWORD | SHIELD | ATTACK | ATTACK_LEFT,
            hands(MAIN_HAND | SWORD, OFF_HAND | SHIELD, false, false, false, true, true));
    }

    @Test void onlyTheActivelyUsedHandCanAim() {
        long bow = MAIN_HAND | BOW, shield = OFF_HAND | SHIELD;
        long pair = bow | shield | RIGHT_HAND | LEFT_HAND;
        assertEquals(pair, hands(bow, shield, false, false, false, false, false));
        assertEquals(pair | USING | USE_LEFT, hands(bow, shield, false, true, true, false, false));
        assertEquals(pair | USING | USE_RIGHT | AIMING, hands(bow, shield, false, true, false, false, false));
        assertEquals(OFF_HAND | RIGHT_HAND | CROSSBOW | LEFT_HANDED | USING | USE_RIGHT | AIMING,
            hands(0, OFF_HAND | CROSSBOW, true, true, true, false, false));
    }
}
