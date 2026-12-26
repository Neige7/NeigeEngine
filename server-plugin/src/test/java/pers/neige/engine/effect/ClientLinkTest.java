package pers.neige.engine.effect;

import java.io.IOException;
import java.util.List;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import static org.junit.jupiter.api.Assertions.*;

class ClientLinkTest {
    private static @NonNull NbtCompound report() {
        return new NbtCompound().putInt("protocol", ClientCapabilities.PROTOCOL)
            .putString("client-version", "1.10.0").putString("manifest", "current")
            .putInt("resource-version", 3).putInt("capabilities", 7);
    }

    private static @NonNull ClientLink check(@NonNull NbtCompound data) {
        return ClientLink.check(data, "current", ClientLink.version("1.9.1"), 3);
    }

    @Test
    void requirementsAreNumericAndRemappingIsOptional() {
        assertFalse(ClientLink.waiting().ready());
        assertTrue(check(report()).ready());
        val base = check(report().putInt("capabilities", 0x80000003));
        assertTrue(base.ready());
        assertFalse(base.supports(ClientCapabilities.REMAP));
        assertEquals(3, base.capabilities());
        assertEquals("missing-features", check(report().putInt("capabilities", 1)).status());
        assertEquals("protocol-mismatch", check(report().putInt("protocol", 0)).status());
        assertEquals("client-outdated", check(report().putString("client-version", "1.9.0")).status());
        for (val invalid : java.util.List.of("", "1.0", "1.9.2-dev", "-1.0.0", "1000000.2.3")) {
            assertEquals("invalid-version", check(report().putString("client-version", invalid)).status());
        }
    }

    @Test
    void modelAnimationAndTrailFeaturesNegotiateIndependently() {
        assertEquals(16777216, ClientCapabilities.ENTITY_MODELS_AUTO);
        assertEquals(33554432, ClientCapabilities.WEAPON_ANIMATIONS);
        assertEquals(67108864, ClientCapabilities.LOCATOR_TRAILS);
        int previous = 16777215;
        assertEquals(previous, check(report().putInt("capabilities", previous)).capabilities());
        for (val flag : java.util.List.of(ClientCapabilities.ENTITY_MODELS_AUTO, ClientCapabilities.WEAPON_ANIMATIONS,
            ClientCapabilities.LOCATOR_TRAILS)) {
            val link = check(report().putInt("capabilities", previous | flag | 0x80000000));
            assertTrue(link.ready());
            assertEquals(previous | flag, link.capabilities());
        }
    }

    @Test
    void dynamicVoiceGroupsUseTheLastPositiveCapabilityBit() {
        assertEquals(1073741824, ClientCapabilities.VOICE_GROUP_UPDATES);
        assertEquals(Integer.MAX_VALUE, ClientCapabilities.SUPPORTED);
        val previous = check(report().putInt("capabilities", 134217727));
        assertTrue(previous.supports(ClientCapabilities.VOICE | ClientCapabilities.VOICE_GROUPS));
        assertFalse(previous.supports(ClientCapabilities.VOICE_GROUP_UPDATES));
        val all = check(report().putInt("capabilities", -1));
        assertEquals(Integer.MAX_VALUE, all.capabilities());
        assertTrue(all.supports(ClientCapabilities.VOICE_GROUP_UPDATES));
    }

    @Test
    void extraCapabilitiesRoundTripWithoutReinterpretingTheOriginalWord() throws IOException {
        assertEquals(1, ClientCapabilities.WORLD_GIF_FACING);
        assertEquals(2, ClientCapabilities.BLOCK_ANIMATION);
        assertEquals(4, ClientCapabilities.CUSTOM_BLOCK_MODELS);
        assertEquals(8, ClientCapabilities.CUSTOM_BLOCK_SPEED);
        assertEquals(16, ClientCapabilities.NAVIGATION_STYLES);
        assertEquals(32, ClientCapabilities.COSTUME_LAYERS);
        assertEquals(64, ClientCapabilities.PLAYER_CONTROLLERS);
        assertEquals(128, ClientCapabilities.PLAYER_WEAPON_ACTIONS);
        assertEquals(255, ClientCapabilities.SUPPORTED_EXTRA);
        val legacy = report().putInt("capabilities", Integer.MAX_VALUE).putString("client-version", "1.10.0");
        val original = check(NbtCodec.decode(NbtCodec.encode(legacy)));
        assertEquals(new ClientLink("ready", "1.10.0", 3, Integer.MAX_VALUE), original);
        assertEquals(4, ClientLink.class.getRecordComponents().length);
        assertTrue(original.supports(ClientCapabilities.KEYS | ClientCapabilities.VOICE_GROUP_UPDATES));
        assertEquals(0, original.readExtra(legacy));
        assertFalse(ClientCapabilities.supportsExtra(original.readExtra(legacy), ClientCapabilities.WORLD_GIF_FACING));

        val report = legacy.putInt("capabilities-extra", ClientCapabilities.SUPPORTED_EXTRA);
        val wire = NbtCodec.decode(NbtCodec.encode(report));
        assertEquals(1, wire.getInt("protocol", 0));
        assertEquals(Integer.MAX_VALUE, wire.getInt("capabilities", 0));
        val link = check(wire);
        assertTrue(link.ready());
        assertEquals(original, link);
        val extra = link.readExtra(wire);
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.WORLD_GIF_FACING));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.BLOCK_ANIMATION));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.WORLD_GIF_FACING | ClientCapabilities.BLOCK_ANIMATION));
        assertFalse(ClientCapabilities.supportsExtra(extra, 0));
        assertFalse(ClientCapabilities.supportsExtra(extra, -1));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.CUSTOM_BLOCK_MODELS));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.CUSTOM_BLOCK_SPEED));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.NAVIGATION_STYLES));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.COSTUME_LAYERS));
        assertFalse(ClientCapabilities.supportsExtra(31, ClientCapabilities.COSTUME_LAYERS));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.PLAYER_CONTROLLERS));
        assertFalse(ClientCapabilities.supportsExtra(63, ClientCapabilities.PLAYER_CONTROLLERS));
        assertTrue(ClientCapabilities.supportsExtra(extra, ClientCapabilities.PLAYER_WEAPON_ACTIONS));
        assertFalse(ClientCapabilities.supportsExtra(127, ClientCapabilities.PLAYER_WEAPON_ACTIONS));
        assertFalse(ClientCapabilities.supportsExtra(extra, 256));
        assertFalse(ClientCapabilities.supportsExtra(extra, ClientCapabilities.WORLD_GIF_FACING | 256));

        val old = report.putString("client-version", "1.10.0").putInt("capabilities-extra", 1);
        val oldLink = check(old);
        assertTrue(oldLink.supports(ClientCapabilities.ITEM_MODELS | ClientCapabilities.BLOCK_REPLACEMENT));
        assertFalse(ClientCapabilities.supportsExtra(oldLink.readExtra(old), ClientCapabilities.BLOCK_ANIMATION));
        val onlyBlock = report.putInt("capabilities-extra", 2);
        assertTrue(ClientCapabilities.supportsExtra(check(onlyBlock).readExtra(onlyBlock), ClientCapabilities.BLOCK_ANIMATION));
        assertFalse(ClientCapabilities.supportsExtra(check(onlyBlock).readExtra(onlyBlock), ClientCapabilities.WORLD_GIF_FACING));
        val previous = report.putString("client-version", "1.10.0").putInt("capabilities-extra", 3);
        val previousLink = check(previous);
        assertTrue(previousLink.supports(ClientCapabilities.ITEM_MODELS | ClientCapabilities.BLOCK_REPLACEMENT));
        assertEquals(3, previousLink.readExtra(previous));
        assertFalse(ClientCapabilities.supportsExtra(previousLink.readExtra(previous), ClientCapabilities.CUSTOM_BLOCK_MODELS));
        val models = report.putString("client-version", "1.10.0").putInt("capabilities-extra", 7);
        assertFalse(ClientCapabilities.supportsExtra(check(models).readExtra(models), ClientCapabilities.CUSTOM_BLOCK_SPEED));
        val speedOnly = report.putString("client-version", "1.10.0").putInt("capabilities", 3).putInt("capabilities-extra", 8);
        val speedLink = check(speedOnly);
        assertFalse(speedLink.supports(ClientCapabilities.ITEM_MODELS));
        assertEquals(ClientCapabilities.CUSTOM_BLOCK_SPEED, speedLink.readExtra(speedOnly));
        val oldNavigation = report.putString("client-version", "1.10.0").putInt("capabilities", Integer.MAX_VALUE)
            .putInt("capabilities-extra", 15);
        assertFalse(ClientCapabilities.supportsExtra(check(oldNavigation).readExtra(oldNavigation), ClientCapabilities.NAVIGATION_STYLES));
    }

    @Test
    void malformedOrUnknownExtensionBitsDoNotPromoteClients() throws IOException {
        for (val invalid : List.of(0, 256, -1, 0x80000001, true, 1L, 4294967297L, 1.5, "1", List.of(1), new NbtCompound())) {
            val data = report().put("capabilities-extra", invalid);
            val wire = NbtCodec.decode(NbtCodec.encode(data));
            val link = check(wire);
            assertTrue(link.ready());
            assertEquals(7, link.capabilities());
            assertEquals(0, link.readExtra(wire), invalid.toString());
        }
        val mixed = report().putInt("capabilities-extra", 1 | 0x40000000);
        assertEquals(1, check(mixed).readExtra(mixed));
        assertFalse(ClientCapabilities.supportsExtra(0x40000001, 0x40000000));
        assertFalse(ClientCapabilities.supportsExtra(-1, ClientCapabilities.WORLD_GIF_FACING));
        val missing = report().putInt("capabilities", 2).putInt("capabilities-extra", 1);
        assertEquals("missing-features", check(missing).status());
        assertEquals(0, check(missing).readExtra(missing));
        val rejected = report().putInt("protocol", 0).putInt("capabilities-extra", 1);
        assertEquals(0, check(rejected).readExtra(rejected));
    }

    @Test
    void cameraCommandsRequireExplicitSupport() {
        assertFalse(check(report()).supports(ClientCapabilities.CAMERA));
        val capable = check(report().putInt("capabilities", 3 | ClientCapabilities.CAMERA));
        assertTrue(capable.ready());
        assertTrue(capable.supports(ClientCapabilities.CAMERA));
        assertFalse(capable.supports(ClientCapabilities.ITEM_MODELS));
    }

    @Test
    void navigationRequiresAnExplicitCapability() {
        assertFalse(check(report()).supports(ClientCapabilities.NAVIGATION));
        val enabled = check(report().putInt("capabilities", 7 | ClientCapabilities.NAVIGATION));
        assertTrue(enabled.ready());
        assertTrue(enabled.supports(ClientCapabilities.NAVIGATION));
    }

    @Test
    void onlyMatchingUnfinishedSessionsCanAdvance() {
        val data = report().putString("revision", "old");
        assertTrue(ClientLink.waiting().accepts("old", data));
        assertFalse(ClientLink.waiting().accepts("new", data));
        assertFalse(check(data).accepts("old", data));
        assertFalse(ClientLink.timedOut().accepts("old", data));
        assertFalse(check(report().putInt("protocol", 0)).accepts("old", data));
        assertFalse(check(report().putString("client-version", "1.0.0")).accepts("old", data));
        assertFalse(check(report().putString("manifest", "wrong")).accepts("old", data));
        for (val retry : java.util.List.of(check(report().putBoolean("failed", true)),
            check(report().putInt("resource-version", 2)))) {
            assertTrue(retry.accepts("old", data));
            assertFalse(retry.accepts("new", data));
        }
    }

    @Test
    void sameStateInAnotherRoundAlwaysHasItsOwnIdentity() {
        val waiting = ClientLink.waiting();
        assertTrue(waiting.isWaiting());
        assertFalse(waiting.isTimedOut());
        assertNotSame(waiting, ClientLink.waiting());
        val timeout = ClientLink.timedOut();
        assertFalse(timeout.isWaiting());
        assertTrue(timeout.isTimedOut());
        assertNotSame(timeout, ClientLink.timedOut());
        for (val data : java.util.List.of(report(), report().putInt("protocol", 0),
            report().putInt("resource-version", 2), report().putBoolean("failed", true))) {
            val link = check(data);
            val next = check(data);
            assertEquals(link, next);
            assertNotSame(link, next);
            assertFalse(link.isWaiting());
            assertFalse(link.isTimedOut());
        }
    }

    @Test
    void repeatedResourceRefusalStillAllowsRecoveryInTheSameRound() {
        val current = report().putString("revision", "same");
        for (val retry : java.util.List.of(report().putInt("resource-version", 2),
            report().putBoolean("failed", true))) {
            retry.putString("revision", "same");
            assertTrue(ClientLink.waiting().accepts("same", retry));
            val first = check(retry);
            assertFalse(first.ready());
            assertTrue(first.accepts("same", retry));
            val repeated = check(retry);
            assertEquals(first, repeated);
            assertFalse(repeated.accepts("other", current));
            assertTrue(repeated.accepts("same", current));
            val recovered = check(current);
            assertTrue(recovered.ready());
            assertFalse(recovered.accepts("same", retry));
            assertFalse(recovered.accepts("same", current));
        }
    }

    @Test
    void failureAndOldManifestNeverPassWithCurrentVersion() {
        assertEquals("resource-error", check(report().putBoolean("failed", true)).status());
        assertEquals("manifest-mismatch", check(report().putString("manifest", "old")).status());
        assertEquals("resource-outdated", check(report().putInt("resource-version", 2)).status());
        assertTrue(ClientLink.check(report().putString("manifest", ""), "", ClientLink.version("1.10.0"), 0).ready());
    }
}
