package pers.neige.engine.effect.navigation;

import java.io.IOException;
import java.util.ArrayList;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.common.network.NavigationCommand;
import pers.neige.engine.common.network.NavigationStyle;
import static org.junit.jupiter.api.Assertions.*;

class NavigationPacketsTest {
    private static final @NonNull ClientLink READY = new ClientLink("ready", "1.0.0", 0, ClientCapabilities.SUPPORTED);
    private static final @NonNull NbtCompound STYLES = new NbtCompound()
        .putCompound("route.左", new NavigationStyle(true, true, true, "guide").data());

    @Test
    void oldClientsGetTheExactOriginalCommandAndNoStyleCatalog() throws IOException {
        val packets = new NavigationPackets(STYLES);
        val old = new ClientLink("ready", "1.0.0", 0, ClientCapabilities.SUPPORTED);
        val reply = new NbtCompound().putString("revision", "one");
        boolean published = packets.attach(reply, old, 15, message -> fail(message));
        assertFalse(published);
        assertFalse(reply.contains("navigations"));
        val payload = packets.command("one", " ~1 ~ ~ 2 ", "route.左", published);
        val wire = GuiPacket.decode(GuiPacket.of("navigate", "effects", payload).encode()).tag();
        assertEquals(new NbtCompound().putString("revision", "one").putString("command", "~1 ~ ~ 2"), wire);
        assertEquals(packets.command("one", "~1 ~ ~ 2", null, true), wire);
        assertNull(packets.command("one", "~1 ~ ~ 2", "unknown", published));
        assertTrue(packets.attach(reply, READY, 31, message -> fail(message)));
        assertEquals(STYLES, reply.getCompound("navigations"));
        val current = packets.command("one", "~1 ~ ~ 2", "route.左", true);
        assertEquals(new NavigationCommand.Styled("route.左", "~1 ~ ~ 2"), NavigationCommand.Styled.fromPacket(current));
        assertEquals("one", current.getString("revision", ""));
    }

    @Test
    void onlyReadyViewersWithBothBitsReceiveStylesAndUnknownReferencesNeverDowngrade() {
        val packets = new NavigationPackets(STYLES);
        val reply = new NbtCompound();
        val noNavigation = new ClientLink("ready", "1.0.0", 0, 3);
        assertFalse(packets.attach(reply, noNavigation, 31, message -> fail(message)));
        assertFalse(packets.attach(reply, new ClientLink("waiting", "", 0, 0), 31, message -> fail(message)));
        assertFalse(reply.contains("navigations"));
        assertTrue(packets.attach(reply, READY, 16, message -> fail(message)));
        assertNull(packets.command("one", "stop", "route.左", true));
        assertNull(packets.command("one", "1 2", "route.左", true));
        assertNull(packets.command("one", "1 2 3", "unknown", true));
        assertFalse(packets.command("one", "stop", null, true).contains("style"));
        val removed = new NavigationPackets(new NbtCompound());
        assertFalse(removed.attach(new NbtCompound(), READY, 31, message -> fail(message)));
        assertNull(removed.command("two", "1 2 3", "route.左", false));
    }

    @Test
    void sizeGuardIncludesTheEnvelopeAndWarnsOnlyOncePerCatalog() throws IOException {
        val packets = new NavigationPackets(STYLES);
        val warnings = new ArrayList<String>();
        val reply = new NbtCompound().putString("revision", "one").putCompound("navigations", STYLES);
        // Keep both the array length and total payload length in the three-byte VarInt range.
        reply.putByteArray("padding", new byte[65536]);
        int bytes = 65536 + 1048576 - GuiPacket.of("effect-data", "effects", reply).encode().length;
        reply.remove("navigations");
        reply.putByteArray("padding", new byte[bytes + 1]);
        for (int i = 0; i < 2; i++) {
            assertFalse(packets.attach(reply, READY, 31, warnings::add));
            assertFalse(reply.contains("navigations"));
        }
        assertTrue(GuiPacket.of("effect-data", "effects", reply).encode().length < 1048576);
        assertFalse(packets.command("one", "1 2 3", "route.左", false).contains("style"));
        assertEquals(1, warnings.size());
        assertTrue(warnings.getFirst().contains("effect-data"));
        reply.putByteArray("padding", new byte[bytes]);
        assertTrue(packets.attach(reply, READY, 31, warnings::add));
        assertEquals(1048576, GuiPacket.of("effect-data", "effects", reply).encode().length);
    }
}
