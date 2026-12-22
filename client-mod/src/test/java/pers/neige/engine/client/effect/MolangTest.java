package pers.neige.engine.client.effect;

import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class MolangTest {
    private final Molang.Variables vars = new Molang.Variables();
    private final Molang.Query q = Molang.Query.clock(1);

    private float run(@NonNull String src) {
        return Molang.compile(src).eval(new Molang.Context(q, vars));
    }

    @Test void controlFlowAndLimits() {
        assertEquals(8, run("t.i=0;loop(10,{t.i=t.i+1; t.i==2?continue; t.i==5?break; t.s=t.s+t.i;});return t.s;"));
        assertEquals(7, run("loop(2,{loop(3,{return 7;});});return 99;"));
        assertEquals(4, run("false?{return 1;}:{t.a=4;};return t.a;"));
        assertEquals(0, run("loop(1024,{loop(1024,{v.x=1;});});return 1;"));
        assertEquals(0, run("math.die_roll(1e9,1,1)"));
        assertEquals(1024, run("loop(1e8,{t.i=t.i+1;});return t.i;"));
        for (val bad : List.of("continue", "break", "'a", "v..i", "loop(1,{", "loop(2,{3;}) foo", "math.ease_out_test(1,2,3)"))
            assertThrows(IllegalArgumentException.class, () -> Molang.compile(bad));
    }

    @Test void typedValuesAndSnapshots() {
        vars.bind(Map.of("array.axis", List.of(1, 4), "q.position", List.of(-2, 3, 7),
            "q.is_item_name_any", Map.of("slot.weapon.mainhand", "minecraft:apple"),
            "q.property", Map.of("foo", 3), "c.riders", List.of(Map.of("q.health", 9), Map.of("q.health", 4))));
        assertEquals(1, run("t.foo.bar=1;v.b=t.foo;t.foo.bar=2;return v.b.bar;"));
        assertEquals(0, run("v.value=0;return v.value ?? 5;"));
        assertEquals(5, run("v.missing ?? 5"));
        assertEquals(7, run("query.position(2)"));
        assertEquals(13, run("for_each(t.e,context.riders,{t.s=t.s+t.e->q.health;});return t.s;"));
        assertEquals(2, run("q.count(q.combine_entities(c.riders))"));
        assertEquals(4, run("array.axis[3.5]"));
        assertEquals(1, run("array.axis[-2]"));
        assertEquals(1, run("Q.is_item_name_any('slot.weapon.mainhand',0,'minecraft:apple')"));
        assertEquals(1, run("Q.is_item_name_any('main_hand','minecraft:apple')"));
        assertEquals(0, run("Q.is_item_name_any('main_hand',1,'minecraft:apple')"));
        assertEquals(0, run("'A'=='a'"));
        assertEquals(3, run("q.has_property('foo') ? q.property('foo') : -1"));
        assertEquals(1, run("q.any('A','b','A') && q.all(2,2,2) && q.in_range(3,2,4) && q.approx_eq(.3,.1+.2)"));
        assertEquals(9, run("q.timer_flag_2 ?? 9"));
    }

    @Test void mathLibrary() {
        for (val prefix : List.of("in", "out", "in_out")) {
            for (val curve : MolangEasing.values()) {
                val call = "math.ease_" + prefix + "_" + curve.name() + "(5,10,";
                assertEquals(5, run(call + "0)"));
                assertEquals(10, run(call + "1)"));
                if ("in_out".equals(prefix)) assertEquals(7.5, run(call + ".5)"), .0001);
            }
        }
        assertEquals(.25f, run("math.ease_in_quad(0,1,.5)"));
        assertEquals(.5f, run("math.hermite_blend(.5)"));
        assertEquals(.25, run("math.inverse_lerp(2,6,3)"));
        assertEquals(-180, run("math.min_angle(540)"));
        assertEquals(-2, run("math.copy_sign(2,-1)"));
        assertEquals(-1, run("math.sign(0)"));
        assertEquals(9, run("math.die_roll_integer(3,3,3)"));
        assertEquals(2, run("math.die_roll(4,.5,.5)"));
        val random = Molang.compile("math.random(1,2)");
        float a = random.eval(new Molang.Context(q, vars));
        assertTrue(a >= 1 && a <= 2);
        assertEquals(a, random.eval(new Molang.Context(q, vars)));
        assertNotEquals(a, random.eval(new Molang.Context(Molang.Query.clock(2), vars)));
        assertEquals(4, run("math.random_integer(4,4)"));
    }

    @Test void initializeOncePerPlaybackAndReplaySameInputs() {
        val source = com.google.gson.JsonParser.parseString("""
            {"neigeengine:molang":{
                "arrays":{"size":[1,6]}, "properties":{"test":"Wave"},
                "initialize":["v.step=1;", "v.invalid=q.unknown;"],
                "pre_animation":["v.height=q.property('test')=='Wave'?array.size[v.step]:0;", "v.step=v.step+1;"]}}
            """).getAsJsonObject();
        val warnings = new java.util.ArrayList<String>();
        val setup = new ModelExpressions(source, warnings::add);
        val inputs = new java.util.HashMap<String, Object>();
        val requested = new java.util.HashSet<String>();
        setup.bind(requested, inputs);
        assertEquals(List.of("neigeengine:molang.initialize[1]"), warnings);
        assertTrue(requested.containsAll(List.of("q.property", "array.size")));
        vars.bind(inputs);
        val expression = Molang.compile("v.height");
        for (float instant : new float[]{0, 0, 1, 1, 2}) {
            val c = new Molang.Context(Molang.Query.clock(instant), vars);
            setup.apply(c);
            assertEquals(instant == 1 ? 1 : 6, expression.eval(c));
        }
    }

    @Test void typedQueryArgumentsAndGeometry() {
        vars.bind(Map.of("q.bone_origin", Map.of("Ring", Map.of("y", 4)),
            "q.get_default_bone_pivot", Map.of("Ring", List.of(0,4,0)),
            "q.is_item_equipped", List.of(false, true), "q.equipped_item_any_tag",
            Map.of("slot.weapon.mainhand", List.of("minecraft:swords")),
            "q.all_tags", List.of("a","b")));
        assertEquals(4, run("q.bone_origin('Ring').y"));
        assertEquals(4, run("q.get_default_bone_pivot('Ring',1)"));
        assertEquals(0, run("q.is_item_equipped"));
        assertEquals(1, run("q.is_item_equipped(1) && q.is_item_equipped('off_hand')"));
        assertEquals(1, run("q.equipped_item_any_tag('slot.weapon.mainhand',0,'minecraft:swords')"));
        assertEquals(1, run("q.equipped_item_any_tag('main_hand','minecraft:swords')"));
        assertEquals(0, run("q.equipped_item_all_tags('main_hand',1,'minecraft:swords')"));
        assertEquals(1, run("q.all_tags('a','b') && !q.all_tags('a','z')"));
        assertEquals(12, run("q.bone_origin('absent').z ?? 12"));
        assertEquals(0, run("loop(1024,{t.obj.previous=t.obj;});return 3;"));
    }

    @Test void queryVocabularyAndCompletedBonePose() {
        assertEquals(306, MolangQueries.NAMES.size());
        for (val name : MolangQueries.NAMES) {
            assertTrue(Float.isFinite(run("query." + name)), name);
            assertTrue(Float.isFinite(run("q." + name + "()")), name);
        }
        val trs = Molang.compile("q.bone_orientation_trs('root').t.y ?? -1");
        val matrix = Molang.compile("q.bone_orientation_matrix('root')[13] ?? -1");
        val context = new Molang.Context(q, vars);
        assertEquals(-1, trs.eval(context));
        assertTrue(context.needsBone("root"));
        context.recordBone("root", Map.of("q.bone_orientation_trs", Map.of("t", Map.of("y", 9)),
            "q.bone_orientation_matrix", List.of(1,0,0,0,0,1,0,0,0,0,1,0,0,9,0,1)));
        assertFalse(context.needsBone("root"));
        assertEquals(-1, matrix.eval(new Molang.Context(q, vars)));
        val next = new Molang.Context(Molang.Query.clock(2), vars);
        assertTrue(next.needsBone("root"));
        assertEquals(9, trs.eval(next));
        assertEquals(9, matrix.eval(next));
    }

    @Test void detachedBlockAndFrameQueries() {
        vars.bind(Map.of("q.block_state", Map.of("axis", "y"), "q.scoreboard", Map.of("coins", 12),
            "q.last_input_mode_is_any", "keyboard_and_mouse", "q.is_owner_identifier_any", "minecraft:fox"));
        assertEquals(1, run("q.has_block_state('axis') && q.block_state('axis')=='y' && !q.has_block_state('age')"));
        assertEquals(12, run("q.scoreboard('coins')"));
        assertEquals(1, run("q.last_input_mode_is_any('touch','keyboard_and_mouse') && q.is_owner_identifier_any('minecraft:fox')"));
        String above = "q.above_top_solid(-.2,2) ?? 99";
        String any = "q.relative_block_has_any_tag(0,-1,0,'a','b') ?? 99";
        String all = "q.block_neighbor_has_all_tags(0,-1,0,'a','b') ?? 99";
        assertEquals(99, run(above));
        assertEquals(99, run(any));
        assertEquals(99, run(all));
        vars.captureBlocks(cell -> {
            if (cell.height()) {
                assertTrue(cell.solid());
                assertEquals(-1, cell.x());
                return 72;
            }
            assertTrue(cell.relative());
            assertEquals(-1, cell.y());
            return List.of("b");
        });
        assertEquals(72, run(above));
        assertEquals(1, run(any));
        assertEquals(0, run(all));
        vars.captureBlocks(cell -> null);
        assertEquals(99, run(any));
        run("loop(100,{t.i=t.i+1; q.heightmap(t.i,0);});");
        int[] count = {0};
        vars.captureBlocks(cell -> ++count[0]);
        assertEquals(32, count[0]);
        for (int i = 1; i <= 35; i++) vars.sampleTime(i);
        assertEquals(35, run("q.last_frame_time"));
        assertEquals(34, run("q.last_frame_time(1)"));
        assertEquals(6, run("q.minimum_frame_time(50)"));
        assertEquals(35, run("q.maximum_frame_time(2)"));
        assertEquals(34, run("q.average_frame_time(2)"));
    }

    @Test void modelFallbackCannotReplaceLiveValuesOrCrossEntityBoundary() {
        vars.bind(Map.of("q.is_stunned", false, "c.player", Map.of("q.health", 0)));
        assertEquals(6, run("v.query.timer_flag_2=6; return q.timer_flag_2 ?? 2;"));
        assertEquals(0, run("v.query.is_stunned=1; return q.is_stunned ?? 2;"));
        assertEquals(2, run("v.query.skin_id=1; return c.player->q.skin_id ?? 2;"));
        assertEquals(0, run("c.player->q.health ?? 2"));
        assertEquals(2, run("c.player->q.max_health ?? 2"));
        assertEquals(4, run("v.query.get_pack_setting.size=4;return q.get_pack_setting('size');"));
        assertThrows(IllegalArgumentException.class, () -> Molang.compile("q.typo ?? 9"));
    }

    @Test void remainingMathAndOperatorPrecedence() {
        for (val literal : List.of("abs(-1)", "floor(1.9)", "ceil(.2)", "trunc(1.1)", "round(.8)",
            "exp(0)", "sqrt(1)", "cos(0)", "sin(90)", "min(2,1)", "max(-1,1)", "mod(5,2)",
            "pow(1,3)", "clamp(4,0,1)", "lerp(-1,3,.5)", "lerprotate(359,3,.5)-360")) {
            assertEquals(1, run("math." + literal), .0001, literal);
        }
        assertEquals(0, run("math.ln(1)+math.acos(1)+math.asin(0)+math.atan(0)+math.atan2(0,1)"));
        assertEquals(Math.PI, run("math.pi"), .0001);
        assertEquals(1, run("true || false && false"));
        assertEquals(1, run("t.x=0;true?{t.x=1;};return t.x;"));
        assertEquals(0, run("t.x=0;false && (t.x=1);return t.x;"));
        assertEquals(0, run("q.noise(0,1)"));
        assertEquals(run("q.noise(1,.3,.7)"), run("q.noise(.99999,.3,.7)"), .001);
        assertNotEquals(0, run("q.noise(.17,.31)"));
    }
}
