package pers.neige.engine.common.network;

import static org.junit.jupiter.api.Assertions.*;

import java.util.List;
import java.util.UUID;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.NavigationCommand.Styled;

class NavigationCommandTest {
    @Test
    void styleIsSeparateFromTheOriginalDestinationAndItsRelativeOrigin() {
        assertEquals(6, NavigationCommand.class.getRecordComponents().length);
        val action = Styled.fromAction("  route.左\t  ~-2.25 ~ -15  ");
        val packet = new NbtCompound().putString("style", "route.左").putString("command", "~-2.25 ~ -15");
        assertEquals(new Styled("route.左", "~-2.25 ~ -15"), action);
        assertEquals(action, Styled.fromPacket(packet));
        assertEquals(-1.75, NavigationCommand.parse(action.command(), 0.5, 65, 42).x());
        val entity = "entity " + UUID.randomUUID() + " 2";
        assertEquals(new Styled("compass", entity), Styled.fromAction("compass " + entity));
        assertNull(NavigationCommand.parse("compass " + entity, 0, 0, 0));
    }

    @Test
    void malformedStyleCannotBeCoercedToAnIdOrStopTheCurrentRoute() {
        for (val invalid : List.of("", "guide", "guide   ", "guide stop", "A\u00a0B 1 2 3", "x".repeat(129) + " 1 2 3")) {
            assertNull(Styled.fromAction(invalid), invalid);
        }
        val data = new NbtCompound().putString("command", "1 2 3");
        assertNull(Styled.fromPacket(data));
        assertNull(Styled.fromPacket(data.putInt("style", 1)));
        assertNotNull(Styled.fromPacket(data.putString("style", "1")));
        assertNull(Styled.fromPacket(data.putString("style", "1 ")));
        assertNull(Styled.fromPacket(data.putString("style", "")));
        assertNull(Styled.fromPacket(data.putString("style", "guide").putInt("command", 123)));
        assertNull(Styled.fromPacket(data.putString("command", " stop ")));
        assertTrue(NavigationCommand.parse("stop", 0, 0, 0).stop());
    }

    @Test
    void combinesAbsoluteAndRelativeCoordinates() {
        assertEquals(new NavigationCommand(false, null, -1.75, 65, -15, 1.5),
            NavigationCommand.parse("~-2.25 ~ -15", 0.5, 65, 42));
        assertEquals(new NavigationCommand(false, null, 10, 64, 36, 0.75),
            NavigationCommand.parse(" 10  64 ~-6 .75 ", 0.5, 65, 42));
        assertTrue(NavigationCommand.parse("stop", 0, 0, 0).stop());
    }

    @Test
    void requiresAnExactEntityIdAndFiniteCoordinates() {
        UUID uuid = UUID.randomUUID();
        assertEquals(uuid, NavigationCommand.parse("entity " + uuid + " 2", 0, 0, 0).entity());
        for (String invalid : List.of("", "stop target", "1 2", "1 2 3 0", "1 2 3 33", "1 2 3 NaN",
            "NaN 1 2", "1 ~Infinity 2", "~30000000 0 0", "0 0 0 1 extra", "entity 1-2-3-4-5", "entity Player")) {
            assertNull(NavigationCommand.parse(invalid, 1, 1, 1), invalid);
        }
    }
}
