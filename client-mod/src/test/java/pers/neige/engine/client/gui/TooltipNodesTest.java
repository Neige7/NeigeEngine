package pers.neige.engine.client.gui;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.IntStream;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.effect.input.KeySession;
import pers.neige.engine.client.evaluator.EvaluationContext;
import pers.neige.engine.client.evaluator.EvaluatorFactory;
import pers.neige.engine.client.node.NodeParser;
import pers.neige.engine.client.node.NodeResolver;
import pers.neige.engine.client.node.impl.DataParser;
import pers.neige.engine.client.node.impl.NbtParser;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.nbt.ItemNodeQuery;
import pers.neige.engine.common.nbt.NbtCodec;
import static org.junit.jupiter.api.Assertions.*;

class TooltipNodesTest {
    private final GuiRefreshController refresh = new GuiRefreshController(null);
    private final Map<String, Object> sections = new HashMap<>();
    private final Map<String, Object> variables = new HashMap<>();
    private final ClientGuiSession screen = (ClientGuiSession) Proxy.newProxyInstance(
        ClientGuiSession.class.getClassLoader(), new Class<?>[]{ClientGuiSession.class},
        (proxy, method, args) -> switch (method.getName()) {
            case "evaluatorSectionCache" -> refresh.sectionCache();
            case "evaluatorSections" -> sections;
            case "evaluatorVariables" -> variables;
            case "evaluatorGlobal" -> Map.of();
            case "tooltipValue" -> refresh.tooltipValue((ItemNodeQuery) args[0]);
            case "hasTooltipVariables" -> variables.containsKey("tooltip-item");
            case "resolveClientValue" -> variables.get(args[0]);
            case "guiValue" -> switch ((String) args[0]) {
                case "width", "height" -> {
                    assertNull(args[1]);
                    yield "width".equals(args[0]) ? "160" : "50";
                }
                case "variable", "client-variable" -> args[1] == null ? null : variables.get(args[1]);
                default -> null;
            };
            default -> throw new AssertionError(method.getName());
        });
    private final EvaluationContext context = new EvaluationContext(screen, "label", "", "");

    private String parse(String text) {
        return NodeResolver.parse(text, context);
    }

    @Test void wireAndActionParsersReachTheSameNodesWithoutLore() throws Exception {
        val actions = new ActionManager();
        val label = new GuiComponentData("lines", "", "label",
            Map.of("text", "<nbt:item.ui.lines|join=\\n>"), List.of(), Map.of());
        val gui = new GuiData("tooltip:sample", "<data::minecraft:custom_data.item.ui.title>",
            160, 50, null, Map.of(), Map.of(), List.of(label), null);
        val received = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(gui.toNbt())));
        assertEquals("1", GuiData.WIRE_VERSION);
        val title = EvaluatorFactory.create(actions.runtime(), String.class, received.title());
        val body = EvaluatorFactory.create(actions.runtime(), String.class, received.components().get(0).values().get("text"));
        refresh.renderTooltip(query -> switch (query.path()) {
            case "minecraft:custom_data`item`ui`title" -> query.component() ? "雪原" : null;
            case "item.ui.lines" -> query.format(2, List.of("Cold", "风")::get);
            case "item`ui`stats`0`label" -> "Speed";
            case "minecraft:custom_name" -> "Map";
            default -> null;
        }, () -> {
            assertEquals("雪原", title.get(context));
            assertEquals("Cold\n风", body.get(context));
            assertEquals("Map Speed", actions.parseNode("<data:minecraft:custom_name> <nbt::item.ui.stats[0].label>",
                new ActionContext(screen, "label", "", "")));
        });
    }

    @Test void privateKeysWinOverShorthandAndUnderscoresArePreserved() {
        sections.put("nbt:title", "section");
        variables.put("data:minecraft:custom_name", "variable");
        refresh.renderTooltip(query -> query.path(), () -> {
            assertEquals("section|variable|title|minecraft:custom_name",
                parse("<nbt:title>|<data:minecraft:custom_name>|<nbt::title>|<data::minecraft:custom_name>"));
            assertEquals("local", NodeResolver.parse("<nbt:title>", context.withArguments(Map.of("nbt:title", "local"))));
            assertEquals("custom_key", parse("<nbt:custom_key>"));
            assertEquals("<unknown:key>", parse("<unknown:key>"));
        });
    }

    @Test void listOperationsDoNotSplitSerializedTextOrTruncateLines() {
        val lines = IntStream.range(0, 513).mapToObj(i -> "第" + i + ", row").toList();
        refresh.renderTooltip(query -> switch (query.path()) {
            case "lines" -> query.format(lines.size(), lines::get);
            case "empty" -> query.format(0, i -> fail());
            default -> null;
        }, () -> {
            assertEquals("513", parse("<nbt:lines|size>"));
            assertEquals(String.join("\n", lines), parse("<nbt::lines|join=\\n>"));
            assertEquals(String.join(", ", lines), parse("<data::lines|join=, >"));
            assertEquals("0/", parse("<nbt:empty|size>/<nbt:empty|join=,>"));
            assertEquals("3", parse("<string::length_<nbt:lines|size>>"));
        });
    }

    @Test void valuesAreTerminalEvenThroughPrivateAliasesAndFormulaTemplates() {
        sections.put("alias", "<nbt:field>");
        sections.put("math", Map.of("type", "calc", "formula", "<alias>"));
        sections.put("template", Map.of("type", "inherit", "template", "<alias>"));
        variables.put("key", "expanded");
        refresh.renderTooltip(query -> "<key>", () -> {
            assertEquals("A<key> / <key>B", parse("A<nbt:field> / <data::field>B"));
            assertEquals("<key>", parse("<alias>"));
            assertEquals("", parse("<string::upper_<alias>>"));
            assertEquals("", parse("<calc::<data:field>>"));
            assertEquals("", parse("<math><template>"));
            assertEquals("expanded", parse("<key>"));
        });
    }

    @Test void itemParsersDeclareTheMapOverloadForReflectiveCallers() throws ReflectiveOperationException {
        val resolver = new NodeResolver();
        for (val parser : List.of(new NbtParser(resolver), new DataParser(resolver))) {
            assertSame(NodeParser.class, parser.getClass().getSuperclass());
            val method = parser.getClass().getDeclaredMethod("parse", EvaluationContext.class, Map.class);
            assertEquals("", method.invoke(parser, context, Map.of()));
        }
    }

    @Test void itemParserMapsIgnoreFieldsEvenDuringTooltipRendering() {
        val resolver = new NodeResolver();
        refresh.renderTooltip(query -> fail("Map arguments must not query item data"), () -> {
            for (val id : List.of("nbt", "data")) {
                val parser = resolver.getNodeParser(id);
                assertEquals("", parser.parse(context));
                assertEquals("", parser.parse(context, Map.of("path", "item.ui.title")));
                assertThrows(NullPointerException.class, () -> parser.parse(null, Map.of()));
                assertThrows(NullPointerException.class, () -> parser.parse(context, (Map<String, Object>) null));
            }
        });
    }

    @Test void guiPropertiesWithoutArgumentsReachTheSessionInBothForms() {
        sections.put("panelHeight", Map.of("type", "gui", "property", "height"));
        assertEquals("160/50/160", parse("<gui::width>/<panelHeight>/<screen::width>"));
        val gui = new NodeResolver().getNodeParser("gui");
        assertEquals("160", gui.parse(context, Map.of("key", "width")));
        assertEquals("50", gui.parse(context, List.of("height")));
    }

    @Test void missingGuiKeysAndArgumentsKeepTheUnresolvedNodeFallback() {
        val gui = new NodeResolver().getNodeParser("gui");
        assertNull(gui.parse(context, List.of()));
        assertNull(gui.parse(context, Map.of()));
        assertNull(gui.parse(context, Map.of("id", "tooltip-name")));
        assertNull(gui.parse(context, List.of(" ")));
        assertNull(gui.parse(context, Map.of("property", "variable")));
        assertEquals("<gui::>/<gui::variable>", parse("<gui::>/<gui::variable>"));
    }

    @Test void tooltipNamesAndMaterialAreLiteralButOrdinaryVariablesKeepTheirSyntax() {
        variables.put("key", "expanded");
        variables.put("tooltip-name", "<key>");
        variables.put("tooltip-item", "minecraft:paper");
        assertEquals("<key>/<key>/minecraft:paper", parse("<tooltip-name>/<var::tooltip-name>/<tooltip-item>"));
        sections.put("fromMap", Map.of("type", "gui", "key", "client-variable", "id", "tooltip-name"));
        assertEquals("<key>/<key>/160", parse("<gui::variable_tooltip-name>/<fromMap>/<gui::width>"));
        assertEquals("", parse("<calc::<gui::variable_tooltip-name>>"));
        sections.put("tooltip-name", "private");
        assertEquals("private", parse("<tooltip-name>"));
        variables.remove("tooltip-item");
        assertEquals("expanded", parse("<var::tooltip-name>"));
    }

    @Test void sameScreenAndSameSessionNeverKeepItemValuesAfterRenderOrFailure() {
        sections.put("alias", "<nbt:title|missing>");
        Function<String, String> cached = key -> refresh.cached("label", null, key, () -> parse("<alias>"));
        refresh.renderTooltip(query -> "one", () -> {
            assertEquals("one", cached.apply("text"));
            assertEquals("one", refresh.cached("gui:title", () -> parse("<nbt:title>")));
            refresh.sectionCache().put("old", "one");
        });
        assertTrue(refresh.sectionCache().isEmpty());
        assertEquals("missing", parse("<alias>"));
        assertThrows(IllegalStateException.class, () -> refresh.renderTooltip(query -> "two", () -> {
            assertEquals("two", cached.apply("text"));
            assertEquals("two", refresh.cached("gui:title", () -> parse("<nbt:title>")));
            throw new IllegalStateException("draw");
        }));
        assertEquals("none", parse("<nbt:title|none>"));
        assertEquals("missing", cached.apply("text"));
        assertEquals("", refresh.cached("gui:title", () -> parse("<nbt:title>")));
    }

    @Test void ordinarySessionsUseDefaultsAndExistingRefreshPoliciesStillApply() {
        val ordinary = new EvaluationContext(new KeySession("input"), "", "", "");
        assertEquals(" / none / ", NodeResolver.parse("<nbt::x> / <data:x|none> / <data::>", ordinary));
        refresh.renderTooltip(query -> fail(), () -> refresh.cached("old", () -> "cached"));
        assertEquals("cached", refresh.cached("old", () -> "new"));
    }
}
