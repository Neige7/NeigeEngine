package pers.neige.engine.client.gui.motion;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.HashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.gui.GuiComponentTransform;

final class UiMotionEngineTest {
    private static final long MS = 1_000_000L;

    @Test
    void increasingTrailRetargetsFromVisibleValueAndReopensCleanly() {
        var engine = new UiMotionEngine(Map.of("channels", Map.of("bar", Map.of(
            "type", "trail", "mode", "increase", "source", "hp", "duration-ms", 100, "easing", "linear"))));
        long base = System.nanoTime();
        engine.tickFrame(base, "", k -> "0");
        engine.tickFrame(base + MS, "", k -> "0.5");
        engine.tickFrame(base + 51 * MS, "", k -> "0.5");
        assertEquals(0.25F, engine.value("bar", -1));
        engine.tickFrame(base + 52 * MS, "", k -> "1");
        assertEquals(0.25F, engine.value("bar", -1));
        engine.resetOpenClock();
        engine.tickFrame(System.nanoTime(), "", k -> "0.7");
        assertEquals(0.7F, engine.value("bar", -1));
        assertEquals(0F, engine.value("bar.delta", -1));
    }

    @Test
    void hoverRespectsDelayAndReversesContinuouslyWithoutLeave() {
        var engine = new UiMotionEngine(Map.of("components", Map.of("label", Map.of(
            "open", Map.of("duration-ms", 1, "to-x", 2),
            "hover", Map.of("delay-ms", 20, "duration-ms", 100, "easing", "linear", "to-x", 12)))));
        long base = System.nanoTime();
        engine.tickFrame(base + 5 * MS, "", k -> "");
        engine.tickFrame(base + 10 * MS, "label", k -> "");
        engine.tickFrame(base + 25 * MS, "label", k -> "");
        assertEquals(2F, engine.applyTransform("label", GuiComponentTransform.DEFAULT).x());
        engine.tickFrame(base + 80 * MS, "label", k -> "");
        assertEquals(7F, engine.applyTransform("label", GuiComponentTransform.DEFAULT).x(), 0.001F);
        engine.tickFrame(base + 81 * MS, "", k -> "");
        assertEquals(7F, engine.applyTransform("label", GuiComponentTransform.DEFAULT).x(), 0.001F);
        engine.tickFrame(base + 220 * MS, "", k -> "");
        assertEquals(2F, engine.applyTransform("label", GuiComponentTransform.DEFAULT).x());
    }

    @Test
    void smoothChannelInterpolatesWithEaseOutCubic() {
        Map<String, Object> config = Map.of(
            "channels", Map.of(
                "hp", Map.of(
                    "type", "smooth",
                    "source", "hp",
                    "duration-ms", 200,
                    "easing", "out-cubic"
                )
            )
        );
        UiMotionEngine engine = new UiMotionEngine(config);
        Map<String, String> vars = new HashMap<>(Map.of("hp", "1.0"));
        long base = System.nanoTime();
        engine.tickFrame(base, "", vars::get);
        assertEquals(1.0F, engine.value("hp", -1.0F), 0.0001F);

        vars.put("hp", "0.5");
        engine.tickFrame(base + 10L * MS, "", vars::get);
        assertEquals(1.0F, engine.value("hp", -1.0F), 0.0001F);

        engine.tickFrame(base + 110L * MS, "", vars::get);
        float mid = engine.value("hp", -1.0F);
        assertTrue(mid < 1.0F && mid > 0.5F, "Expected intermediate smoothed value, got " + mid);
        assertEquals(0.5F + 0.5F * (1.0F - UiMotionEngine.ease("out-cubic", 0.5F)), mid, 0.01F);

        engine.tickFrame(base + 220L * MS, "", vars::get);
        assertEquals(0.5F, engine.value("hp", -1.0F), 0.0001F);
        assertEquals(0.5F, engine.value("hp.target", -1.0F), 0.0001F);
    }

    @Test
    void trailChannelHoldsDuringDelayFollowsDecreaseAndSnapsOnIncrease() {
        Map<String, Object> config = Map.of(
            "channels", Map.of(
                "loss", Map.of(
                    "type", "trail",
                    "source", "hp",
                    "mode", "decrease",
                    "delay-ms", 180,
                    "duration-ms", 400,
                    "easing", "linear"
                )
            )
        );
        UiMotionEngine engine = new UiMotionEngine(config);
        Map<String, String> vars = new HashMap<>(Map.of("hp", "1.0"));
        long base = System.nanoTime();
        engine.tickFrame(base, "", vars::get);
        assertEquals(1.0F, engine.value("loss", -1.0F), 0.0001F);
        assertEquals(0.0F, engine.value("loss.active", -1.0F), 0.0001F);

        // Decrease triggers delayed trail.
        vars.put("hp", "0.4");
        engine.tickFrame(base + 10L * MS, "", vars::get);
        assertEquals(1.0F, engine.value("loss.active", -1.0F), 0.0001F);

        // Still inside 180ms hold window.
        engine.tickFrame(base + 150L * MS, "", vars::get);
        assertEquals(1.0F, engine.value("loss", -1.0F), 0.0001F);

        // Halfway through 400ms linear catch-up (10 + 180 + 200 = 390ms).
        engine.tickFrame(base + 390L * MS, "", vars::get);
        assertEquals(0.7F, engine.value("loss", -1.0F), 0.02F);

        // Healing snaps trail immediately to new target.
        vars.put("hp", "0.9");
        engine.tickFrame(base + 400L * MS, "", vars::get);
        assertEquals(0.9F, engine.value("loss", -1.0F), 0.0001F);
        assertEquals(0.0F, engine.value("loss.active", -1.0F), 0.0001F);
    }

    @Test
    void pulseChannelRespectsConditionVariable() {
        Map<String, Object> config = Map.of(
            "channels", Map.of(
                "warn", Map.of(
                    "type", "pulse",
                    "condition-var", "low_hp",
                    "min", 0.3,
                    "max", 1.0,
                    "idle", 0.0,
                    "period-ms", 1000
                )
            )
        );
        UiMotionEngine engine = new UiMotionEngine(config);
        Map<String, String> vars = new HashMap<>(Map.of("low_hp", "false"));
        long base = System.nanoTime();
        engine.tickFrame(base, "", vars::get);
        assertEquals(0.0F, engine.value("warn", -1.0F), 0.0001F);

        vars.put("low_hp", "true");
        engine.tickFrame(base + 250L * MS, "", vars::get);
        float active = engine.value("warn", -1.0F);
        assertTrue(active >= 0.3F && active <= 1.0F, "Expected pulse inside [0.3, 1.0], got " + active);
    }

    @Test
    void componentOpenHoverLeaveAndHideAfterWork() {
        Map<String, Object> config = Map.of(
            "components", Map.of(
                "flash", Map.of(
                    "open", Map.of(
                        "delay-ms", 0,
                        "duration-ms", 100,
                        "from-alpha", 1.0,
                        "to-alpha", 0.0,
                        "hide-after", true
                    )
                ),
                "bar", Map.of(
                    "trigger-by", "tab-btn",
                    "hover", Map.of("duration-ms", 100, "to-alpha", 1.0, "to-scale-x", 1.0, "easing", "linear"),
                    "leave", Map.of("duration-ms", 100, "to-alpha", 0.0, "to-scale-x", 0.2, "easing", "linear")
                )
            )
        );
        UiMotionEngine engine = new UiMotionEngine(config);
        long base = System.nanoTime();

        // Initially leave state applied when open is absent.
        GuiComponentTransform initBar = engine.applyTransform("bar", GuiComponentTransform.DEFAULT);
        assertEquals(0.0F, initBar.alpha(), 0.0001F);
        assertEquals(0.2F, initBar.scaleX(), 0.0001F);
        assertFalse(engine.isHiddenByMotion("flash"));

        // Hover trigger-by starts bar transition.
        engine.tickFrame(base + 20L * MS, "tab-btn", k -> "");
        engine.tickFrame(base + 70L * MS, "tab-btn", k -> "");
        GuiComponentTransform midBar = engine.applyTransform("bar", GuiComponentTransform.DEFAULT);
        assertEquals(0.5F, midBar.alpha(), 0.05F);
        assertEquals(0.6F, midBar.scaleX(), 0.05F);

        // After 100ms, flash hides and bar reaches full hover state.
        engine.tickFrame(base + 150L * MS, "tab-btn", k -> "");
        assertTrue(engine.isHiddenByMotion("flash"));
        GuiComponentTransform fullBar = engine.applyTransform("bar", GuiComponentTransform.DEFAULT);
        assertEquals(1.0F, fullBar.alpha(), 0.0001F);
        assertEquals(1.0F, fullBar.scaleX(), 0.0001F);

        // Reset clock restores flash visibility.
        engine.resetOpenClock();
        assertFalse(engine.isHiddenByMotion("flash"));
    }

    @Test
    void easingEndpointsAreBounded() {
        for (String kind : new String[]{"linear", "out-quad", "out-cubic", "in-out-cubic"}) {
            assertEquals(0.0F, UiMotionEngine.ease(kind, 0.0F), 0.0001F);
            assertEquals(1.0F, UiMotionEngine.ease(kind, 1.0F), 0.0001F);
            assertEquals(0.0F, UiMotionEngine.ease(kind, -0.5F), 0.0001F);
            assertEquals(1.0F, UiMotionEngine.ease(kind, 1.5F), 0.0001F);
        }
    }
}
