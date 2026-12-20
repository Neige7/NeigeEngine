package pers.neige.engine.common.network;

import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CameraCommandTest {
    @Test
    void distinguishesWorldAndEntityAndPreservesPresetName() {
        final UUID target = UUID.randomUUID();
        assertEquals(new CameraCommand.Focus("test-shot", target, 0, 0, 0),
            CameraCommand.parse("focus test-shot " + target));
        assertEquals(new CameraCommand.Focus("flyby", null, 20.5, -2, 1),
            CameraCommand.parse(" focus   flyby 20.5 -2 1 "));
        assertEquals(new CameraCommand.Mark(-1), CameraCommand.parse("mark"));
        assertEquals(new CameraCommand.Mark(0), CameraCommand.parse("mark 0"));
        assertEquals(new CameraCommand.Edit(3, "tick", 71999), CameraCommand.parse("edit 3 tick 71999"));
        assertEquals(new CameraCommand.Remove(5), CameraCommand.parse("remove 5"));
        assertEquals(CameraCommand.Control.STOP, CameraCommand.parse("stop"));
    }

    @Test
    void rejectsInexactOrUnboundedArgumentsOnBothEnds() {
        for (String input : List.of("", "record extra", "mark -1", "remove 72000", "edit 1 foo 0",
            "edit 0 pitch 90.01", "edit 1 roll -3601", "edit 2 fov-scale NaN", "edit 5 fov-scale 0.09",
            "edit 1 tick 1.25", "edit 2 x Infinity", "focus test 1-1-1-1-1", "focus test 1 2",
            "focus test 1 2 30000001", "focus test NaN 1 2", "focus " + "a".repeat(256) + " 1 2 3")) {
            assertThrows(IllegalArgumentException.class, () -> CameraCommand.parse(input), input);
        }
    }
}
