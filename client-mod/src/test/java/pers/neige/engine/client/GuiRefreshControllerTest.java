package pers.neige.engine.client;

import static org.junit.jupiter.api.Assertions.assertEquals;

import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.GuiRefreshController;
import pers.neige.engine.common.gui.GuiRefreshData;

class GuiRefreshControllerTest {
    @Test
    void componentPoliciesRefreshIndependently() {
        GuiRefreshController controller = new GuiRefreshController(
            new GuiRefreshData("never", 20, 20));
        AtomicInteger staticReads = new AtomicInteger();
        AtomicInteger tickingReads = new AtomicInteger();
        GuiRefreshData tick = new GuiRefreshData("tick", 1, 1);

        assertEquals(1, controller.cached("static", null, "value", staticReads::incrementAndGet));
        assertEquals(1, controller.cached("static", null, "value", staticReads::incrementAndGet));
        assertEquals(1, controller.cached("dynamic", tick, "value", tickingReads::incrementAndGet));
        controller.tick();
        assertEquals(1, controller.cached("static", null, "value", staticReads::incrementAndGet));
        assertEquals(2, controller.cached("dynamic", tick, "value", tickingReads::incrementAndGet));
    }

    @Test
    void cooldownDoesNotRecomputeBeforeItsBoundary() {
        GuiRefreshController controller = new GuiRefreshController(
            new GuiRefreshData("never", 20, 20));
        AtomicInteger reads = new AtomicInteger();
        GuiRefreshData cooldown = new GuiRefreshData("frame-cooldown", 1, 2);

        controller.frame();
        controller.cached("component", cooldown, "value", reads::incrementAndGet);
        assertEquals(1, controller.cached("component", cooldown, "value", reads::incrementAndGet));
        controller.frame();
        assertEquals(1, controller.cached("component", cooldown, "value", reads::incrementAndGet));
        controller.frame();
        assertEquals(2, controller.cached("component", cooldown, "value", reads::incrementAndGet));
    }
}
