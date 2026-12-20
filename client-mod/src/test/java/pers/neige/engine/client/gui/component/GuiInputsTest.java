package pers.neige.engine.client.gui.component;

import java.lang.reflect.Proxy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiInputData;
import pers.neige.engine.common.nbt.NbtCodec;
import static org.junit.jupiter.api.Assertions.*;

class GuiInputsTest {
    @Test
    void wirePreservesEditorLimitsAndExplicitChangeActions() throws Exception {
        for (val events : List.of(List.<String>of(), List.of("change"))) {
            val wire = new GuiComponentData("form$body", "form", "textarea", Map.of("max-length", 5), events, Map.of());
            val data = GuiComponentData.fromNbt(NbtCodec.decode(NbtCodec.encode(wire.toNbt())));
            val area = GuiInputData.read(data.type(), data.values().get("max-length"));
            assertEquals("中文\n正文", area.normalize("中文\r\n正文一"));
            assertEquals("form$body", data.id());
            assertTrue(data.serverActionsDeclared());
            assertEquals(events, data.serverActions());
        }
    }

    @Test
    void namedActionsAndNodesUseTheSameFieldWithoutExpandingUserText() {
        val drafts = new HashMap<String, String>();
        val screen = (ClientGuiSession) Proxy.newProxyInstance(ClientGuiSession.class.getClassLoader(),
            new Class<?>[]{ClientGuiSession.class}, (proxy, method, args) -> switch (method.getName()) {
                case "setInput" -> {
                    drafts.put((String) args[0], (String) args[1]);
                    yield true;
                }
                case "guiValue" -> "input".equals(args[0]) ? drafts.get(args[1]) : "";
                case "componentValue" -> "value".equals(args[1]) ? drafts.get(args[0]) : "";
                case "evaluatorGlobal", "evaluatorSectionCache" -> new HashMap<>();
                default -> throw new UnsupportedOperationException(method.getName());
            });
        val actions = new ActionManager();
        val context = new ActionContext(screen, "submit", "click", "");
        val body = "正文第一行\n<gui::input_subject>";
        assertTrue(context.client().setInput("form$body", body));
        val assign = actions.compile("client-set-input: subject 新 标题");
        assertFalse(assign.canRunInOtherThread());
        actions.execute(List.of(assign), context).join();
        assertEquals("新 标题", actions.parseNode("<gui::input_subject>", context));
        assertEquals(body, actions.parseNode("<component::form$body_value>", context));
        assertEquals(body, context.client().getInput("form$body"));
        actions.execute(List.of(actions.compile("client-set-input: subject")), context).join();
        assertEquals("", context.client().getInput("subject"));
        assertEquals(body, context.client().getInput("form$body"));
    }
}
