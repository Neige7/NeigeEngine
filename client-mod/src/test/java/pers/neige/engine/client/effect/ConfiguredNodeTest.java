package pers.neige.engine.client.effect;

import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.effect.input.KeySession;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.gui.GuiRefreshController;
import pers.neige.engine.client.node.NodeResolver;
import pers.neige.engine.common.nbt.NbtCompound;
import static org.junit.jupiter.api.Assertions.*;

class ConfiguredNodeTest {
    private final @NonNull ActionManager manager = new ActionManager();
    private final @NonNull KeySession screen = new KeySession("test");
    private final @NonNull ActionContext context = new ActionContext(screen, "label", "press", "");

    @AfterEach void clear() { manager.nodes().clearConfigured(); }

    @Test void bothResolversUseTheSameTreeAndKeepArgumentsLocal() {
        val spec = Map.of("value", "root", "default-value", "unknown",
            "literals", List.of(Map.of("key", "op", "names", List.of("times", "t"),
                "argument", Map.of("key", "amount", "type", "integer", "min", 1, "max", 9,
                    "value", "<identifier>:<op>:<amount>:<amount_success>:<nextParam>", "fail-value", "bad"))));
        manager.nodes().loadConfigured(new NbtCompound().put("demo", spec), manager.runtime());
        screen.evaluatorGlobal().put("amount", 72);
        val caller = manager.evaluation(context);
        assertEquals("root|unknown|bad", manager.parseNode("<demo::>|<demo::none>|<demo::t_10>", context));
        assertEquals("demo:t:3:true:rest", NodeResolver.parse("<demo::t_3_rest>", caller));
        assertEquals("demo:times:4:true:last", manager.parseNode("<DEMO::times_4_last>", context));
        val child = caller.withArguments(Map.of("amount", 12));
        assertEquals(12, child.global().get("amount"));
        child.putGlobal("amount", 2);
        assertEquals(2, child.withSectionCache(null).global().get("amount"));
        assertEquals(72, caller.global().get("amount"));
        assertTrue(caller.sectionCache().isEmpty());
        assertEquals(1, manager.nodes().configuredCount());
        manager.nodes().loadConfigured(null, manager.runtime());
        assertEquals("<demo::>", manager.parseNode("<demo::>", context));
        assertEquals("<demo::>", NodeResolver.parse("<demo::>", caller));
        assertNotNull(manager.nodes().getNodeParser("number"));
    }

    @Test void cyclesCannotOverflowAndReloadReplacesBothEntryPoints() {
        val nodes = new NbtCompound().put("first", Map.of("value", "<second::>"))
            .put("second", Map.of("value", "<first::>"));
        manager.nodes().loadConfigured(nodes, manager.runtime());
        assertEquals("<first::>", manager.parseNode("<first::>", context));
        assertEquals("client-node-cycle:first", screen.getLastEvent());
        manager.nodes().loadConfigured(new NbtCompound().put("first", Map.of("value", "new")), manager.runtime());
        assertEquals("new|<second::>", NodeResolver.parse("<first::>|<second::>", manager.evaluation(context)));
        assertEquals("new", manager.parseNode("<first::>", context));
    }

    @Test void liveGuiDropsPrivateAndComponentCachesOnCatalogChange() {
        val refresh = new GuiRefreshController(null);
        refresh.sectionCache().put("amount", "old");
        assertEquals("old", refresh.cached("label", null, "text", () -> "old"));
        assertEquals("old", refresh.cached("label", null, "text", () -> "new"));
        manager.nodes().loadConfigured(new NbtCompound().put("demo", Map.of("value", "new")), manager.runtime());
        assertEquals("new", refresh.cached("label", null, "text", () -> "new"));
        assertTrue(refresh.sectionCache().isEmpty());
        manager.nodes().clearConfigured();
        assertEquals("removed", refresh.cached("label", null, "text", () -> "removed"));
    }

    @Test void malformedSessionDoesNotLeakAnyPartialOrStaleDefinitions() {
        val nodes = new NbtCompound().put("old", Map.of("value", "old"));
        manager.nodes().loadConfigured(nodes, manager.runtime());
        for (val invalid : List.of(new NbtCompound().put("gui", Map.of("value", "bad")),
            new NbtCompound().put("another", Map.of("value", "ok")).put("badjs", Map.of("value", "js: (")))) {
            assertThrows(IllegalArgumentException.class, () -> manager.nodes().loadConfigured(invalid, manager.runtime()));
            assertEquals(0, manager.nodes().configuredCount());
            assertEquals("<old::>|<another::>", NodeResolver.parse("<old::>|<another::>", manager.evaluation(context)));
        }
    }
}
