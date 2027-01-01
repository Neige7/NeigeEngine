package pers.neige.engine.client.gui.component.impl;

import com.google.gson.JsonParser;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class ItemDisplayTest {
    private final Map<String, String> vars = new HashMap<>();

    private ItemDisplay display(String json) {
        return new ItemDisplay(JsonParser.parseString(json).getAsJsonObject());
    }

    @Test
    void updatesBindOnceWithoutEvaluatingValues() {
        var spec = display("{'item-stack':'<preview>',badge:'<amount>',lines:['说明 <note>','<more>'],"
            + "'show-tooltip':true,when:'<on>',mark:'<mark>',required:'<must>'}");
        assertNull(spec.resolve(vars::get));
        vars.put("on", "1");
        vars.put("preview", "YQ==");
        vars.put("amount", "99+");
        vars.put("note", "<another>");
        vars.put("another", "wrong");
        vars.put("more", "Line $1\n\n<js::x>");
        var first = spec.resolve(vars::get);
        assertEquals("YQ==", first.encoded());
        assertEquals("99+", first.badge());
        assertEquals(List.of("说明 <another>", "Line $1", "<js::x>"), first.lines());
        assertTrue(first.tooltip());
        assertTrue(first.decorations());
        assertFalse(first.mark());
        vars.put("mark", "true");
        vars.put("preview", "Yg==");
        assertTrue(spec.resolve(vars::get).mark());
        assertEquals("Yg==", spec.resolve(vars::get).encoded());
        vars.put("preview", "");
        assertTrue(spec.resolve(vars::get).acceptsEmpty());
        vars.put("must", "true");
        assertFalse(spec.resolve(vars::get).acceptsEmpty());
        vars.put("on", "false");
        assertNull(spec.resolve(vars::get));
    }

    @Test
    void keepsSourceTypesDistinctAndUsesOnlyNonnegativeInventoryIndices() {
        var inventory = display("{'inventory-slot':'<slot>',decorations:false,draw:false,'show-tooltip':true}");
        for (var invalid : List.of("", "mainhand", "-1", "container:1", "0.1", "2147483648", "<other>")) {
            vars.put("slot", invalid);
            assertNull(inventory.resolve(vars::get));
        }
        vars.put("slot", "0");
        var value = inventory.resolve(vars::get);
        assertEquals(0, value.slot());
        assertFalse(value.draw());
        assertNull(value.icon(18, 18));
        assertFalse(value.decorations());
        assertTrue(value.tooltip());
        assertNull(value.encoded());
        assertNull(display("{'inventory-slot':1,'item-stack':'YQ=='}").resolve(vars::get));
        assertNull(display("{'item-stack':{js:'x'}}").resolve(vars::get));
    }

    @Test
    void tooltipTemplatesNeverScheduleNestedPreviewsAndLegacyVariablesAreLiteral() {
        var template = JsonParser.parseString("{item:'<tooltip-item>','show-tooltip':true}").getAsJsonObject();
        assertFalse(ItemDisplay.enabled(template));
        assertEquals("material", ItemDisplay.variable(JsonParser.parseString("'<material>'")));
        assertNull(ItemDisplay.variable(JsonParser.parseString("'<gui::variable_material>'")));
        assertNull(ItemDisplay.variable(JsonParser.parseString("{type:'condition'}")));
    }

    @Test
    void tooltipOwnsOnlyItsPaintedIdentityAndReturnsImmutableLiteralLines() {
        var value = display("{'show-tooltip':true,lines:['<note>','Details']}");
        vars.put("note", "<js::literal>");
        var frame = value.resolve(vars::get);
        Object painted = new String("same");
        Object other = new String("same");
        var lines = frame.tooltipLines(painted, painted, true, false, false, () -> frame.current(vars::get));
        assertSame(frame.lines(), lines);
        assertEquals(List.of("<js::literal>", "Details"), lines);
        assertThrows(UnsupportedOperationException.class, () -> lines.add("x"));
        assertNull(frame.tooltipLines(painted, other, true, false, false, () -> fail("equal but distinct")));
        assertNull(frame.tooltipLines(painted, null, true, false, false, () -> fail("no item")));
        assertNull(frame.tooltipLines(painted, painted, false, false, false, () -> fail("another cell")));
        assertNull(frame.tooltipLines(painted, painted, true, true, false, () -> fail("carried")));
        assertNull(frame.tooltipLines(painted, painted, true, false, true, () -> fail("hidden")));
        assertNull(frame.tooltipLines(painted, painted, true, false, false, () -> false));
    }

    @Test
    void legacyVisibleStackCanMatchWithoutLinesButDisabledTooltipCannot() {
        Object stack = new Object();
        var spec = display("{'inventory-slot':0,'show-tooltip':'<enabled>'}");
        vars.put("enabled", "true");
        var visible = spec.resolve(vars::get);
        // Forge 1.20.1 has no whole-stack hide flag. Empty lines are still a positive match.
        assertEquals(List.of(), visible.tooltipLines(stack, stack, true, false, false, () -> true));
        vars.put("enabled", "false");
        assertFalse(visible.current(vars::get));
        assertNull(spec.resolve(vars::get).tooltipLines(stack, stack, true, false, false, () -> fail("disabled")));
    }

    @Test
    void changingBindingsInvalidatesTheFrameWithoutEvaluatingOrReplacingItsLines() {
        var spec = display("{'item-stack':'<source>','show-tooltip':true,lines:['<note>','<note>']}");
        vars.put("source", "YQ==");
        vars.put("note", "<other>");
        var frame = spec.resolve(vars::get);
        var reads = new HashMap<String, Integer>();
        assertTrue(frame.current(key -> {
            reads.merge(key, 1, Integer::sum);
            return vars.get(key);
        }));
        assertEquals(Map.of("source", 1, "note", 1), reads);
        vars.put("other", "ignored");
        assertTrue(frame.current(vars::get));
        vars.put("note", "新提示");
        Object painted = new Object();
        assertNull(frame.tooltipLines(painted, painted, true, false, false, () -> frame.current(vars::get)));
        assertEquals(List.of("<other>", "<other>"), frame.lines());
        var next = spec.resolve(vars::get);
        assertEquals(List.of("新提示", "新提示"), next.lines());
        vars.put("source", "Yg==");
        assertFalse(next.current(vars::get));
    }

    @Test
    void materialAndQuantityAreLiteralAndLegacyItemsDoNotOptIn() {
        assertFalse(ItemDisplay.enabled(JsonParser.parseString("{item:'<tooltip-item>',count:4}").getAsJsonObject()));
        var spec = display("{item:'<kind>',count:'<n>','show-tooltip':true}");
        vars.put("kind", "<js::x>");
        assertEquals("<js::x>", spec.material(vars::get));
        vars.put("kind", "minecraft:diamond");
        vars.put("n", "13");
        var value = spec.resolve(vars::get);
        assertEquals("minecraft:diamond", value.material());
        assertEquals(13, value.count());
        assertNull(value.badge());
        assertTrue(value.draw());
        assertEquals(new ItemDisplay.Icon(8f, 10f, 1f, null), value.icon(32, 36));
    }

    @Test
    void clampsIconToInsetAndSeparatesDecorationFromTheStackCount() {
        var spec = display("{'item-stack':'YQ==','item-size':28,inset:2,count:'<amount>'}");
        vars.put("amount", "2k");
        var value = spec.resolve(vars::get);
        assertEquals(new ItemDisplay.Icon(4f, 6f, 1.75f, ""), value.icon(36, 40));
        assertEquals(new ItemDisplay.Icon(8f, 2f, .875f, ""), value.icon(30, 18));
        assertNull(value.icon(4, 20));
        assertEquals("2k", value.badge());
        assertFalse(value.tooltip());
        assertFalse(value.acceptsEmpty());
        assertNull(display("{'item-size':0}").resolve(vars::get));
        assertNull(display("{inset:-1}").resolve(vars::get));
    }
}
