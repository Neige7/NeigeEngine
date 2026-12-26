package pers.neige.engine.client.effect;

import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SecondOrderTest {
    private static float draw(Molang.Expression expression, Molang.Variables vars, float instant, float input) {
        val context = new Molang.Context(Molang.Query.clock(instant), vars);
        context.time = input;
        return expression.eval(context);
    }

    @Test void sharesOneStepAcrossDrawPassesButNotActors() {
        val follow = Molang.compile("math.second_order('tip', q.anim_time, 2, .8, 0)");
        val actor = new Molang.Variables();
        assertEquals(0, draw(follow, actor, 0, 0));
        float value = draw(follow, actor, .05f, 10);
        assertTrue(value > 0 && value < 10);
        assertEquals(value, draw(follow, actor, .05f, -10));
        assertEquals(-10, draw(follow, new Molang.Variables(), .05f, -10));
        for (int i = 2; i <= 40; i++) value = draw(follow, actor, i * .05f, 10);
        assertEquals(10, value, .001f);
        assertEquals(7, draw(follow, actor, 4, 7));
        assertEquals(-1, draw(follow, actor, 0, -1));
    }

    @Test void boundsStateAndFallsBackToTheInput() {
        val actor = new Molang.Variables();
        for (int i = 0; i < 64; i++) {
            val expr = Molang.compile("math.second_order('bone" + i + "',q.anim_time,3,1,0)");
            assertEquals(0, draw(expr, actor, 0, 0));
        }
        val extra = Molang.compile("math.second_order('extra',q.anim_time,3,1,0)");
        assertEquals(4, draw(extra, actor, 0, 4));
        assertEquals(8, draw(extra, actor, .05f, 8));
        assertThrows(IllegalArgumentException.class, () -> Molang.compile("math.second_order(v.key,1,2,3,4)"));
        assertThrows(IllegalArgumentException.class, () -> Molang.compile("math.second_order('',1,2,3,4)"));
    }

    @Test void stableAtLowFrameRatesAndDisabledAtZeroFrequency() {
        val follower = new SecondOrder();
        float value = follower.sample(0, 0, 30, .8f, 1);
        for (int n = 1; n <= 40; n++) value = follower.sample(n * .25f, 2, 30, .8f, 1);
        assertEquals(2, value, .001f);
        assertEquals(-12, follower.sample(10.1f, -12, 0, 1, 0));
    }
}
