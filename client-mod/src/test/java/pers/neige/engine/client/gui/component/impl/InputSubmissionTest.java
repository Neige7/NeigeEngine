package pers.neige.engine.client.gui.component.impl;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import lombok.val;
import org.junit.jupiter.api.Test;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ClientScriptContext;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.ActionType;
import pers.neige.engine.client.gui.ClientGuiSession;
import pers.neige.engine.common.gui.GuiInputData;
import static org.junit.jupiter.api.Assertions.*;

class InputSubmissionTest {
    private final ActionManager manager = new ActionManager();
    private final List<String> writes = new ArrayList<>();
    private final Map<String, String> variables = new HashMap<>();
    private String draft = "  标题𠮷 <gui::input_draft>  ";
    private final ClientGuiSession screen = (ClientGuiSession) Proxy.newProxyInstance(
        ClientGuiSession.class.getClassLoader(), new Class<?>[]{ClientGuiSession.class},
        (proxy, method, args) -> switch (method.getName()) {
            case "guiValue", "componentValue" -> draft;
            case "setInput" -> {
                draft = (String) args[1];
                writes.add(draft);
                yield true;
            }
            case "evaluatorGlobal", "evaluatorSectionCache" -> new HashMap<>();
            case "recordClientEvent" -> null;
            case "resolveClientValue" -> variables.getOrDefault(args[0], "");
            default -> throw new UnsupportedOperationException(method.getName());
        });

    private InputSubmission binding(String type, Object actions) {
        val values = Map.of("submit-on-enter", actions, "trim-nonblank", true, "clear-on-submit", true);
        return new InputSubmission(GuiInputData.readOptions(type, values::get), manager);
    }

    @Test
    void guardUsesActionBindingsAndDoesNotCompilePlayerText() throws Exception {
        val context = new ActionContext(screen, "draft", "submit-on-enter", draft);
        val bindings = new ClientScriptContext("form", "draft", context.actionId(), draft, Map.of(),
            context.global(), context.client()).bindings(null);
        val guard = manager.compileCondition("client.getVariable('busy') != 'true' && value.length > 0");
        assertNotNull(guard);
        assertEquals(true, guard.eval(bindings));
        variables.put("busy", "true");
        assertEquals(false, guard.eval(bindings));
    }

    @Test
    void disabledFlagsPreserveWhitespaceAndDoNotClear() {
        val received = new ArrayList<String>();
        manager.registerSync("test", (ctx, text) -> { received.add(text); return ActionResult.SUCCESS; });
        val values = Map.of("submit-on-enter", "test: <gui::input_draft>");
        val options = GuiInputData.readOptions("input", values::get);
        new InputSubmission(options, manager).submit(screen, "draft", draft);
        assertEquals(List.of(draft), received);
        assertTrue(writes.isEmpty());
    }

    @Test
    void onlyEligibleSingleLineEditorsClaimEnter() {
        val post = Map.of("type", "post", "channel", "preview", "input", Map.of("subject", "<gui::input_draft>"));
        assertEquals(ActionType.POST, manager.compile(post).getType());
        val normal = binding("textbox", post);
        assertTrue(normal.accepts(true, false, true, false));
        assertFalse(normal.accepts(false, true, true, false));
        assertFalse(normal.accepts(true, false, false, false)); // Hidden, clipped or read-only.
        assertFalse(normal.accepts(true, false, true, true)); // IME composition.
        val fallback = binding("input", Map.of("actions", post, "unfocused", true));
        assertTrue(fallback.accepts(false, true, true, false));
        assertFalse(fallback.accepts(false, false, true, false));
        assertFalse(fallback.accepts(false, true, false, false));
        assertFalse(binding("textarea", post).accepts(true, false, true, false));
        assertFalse(binding("input", false).accepts(true, false, true, false));
    }

    @Test
    void normalizedDraftIsReadOnceBeforeClearAndALateResponseCannotEraseMoreTyping() {
        val response = new CompletableFuture<ActionResult>();
        val received = new ArrayList<String>();
        manager.register("preview", false, (context, content) -> {
            received.add(content);
            received.add(context.value());
            received.add(manager.parseNode("<component::draft_value>", context));
            return response;
        });
        val value = draft.strip();
        binding("input", "preview: <gui::input_draft>").submit(screen, "draft", draft);
        assertEquals(List.of(value, value, value), received);
        assertEquals(List.of(value, ""), writes);
        draft = "next";
        response.complete(ActionResult.SUCCESS);
        assertEquals("next", draft);
    }

    @Test
    void blankInvalidConditionAndStoppedActionsDoNotClear() {
        val sent = new ArrayList<String>();
        manager.registerSync("test", (ctx, text) -> { sent.add(text); return ActionResult.STOP; });
        binding("input", "test: data").submit(screen, "draft", " 　");
        binding("input", Map.of("condition", "(", "actions", "test: data")).submit(screen, "draft", draft);
        assertTrue(sent.isEmpty());
        assertTrue(writes.isEmpty());
        val original = draft;
        binding("input", Map.of("type", "missing")).submit(screen, "draft", draft);
        assertEquals(original, draft);
        binding("input", "test: data").submit(screen, "draft", draft);
        assertEquals(List.of("data"), sent);
        assertEquals(original, draft);
        assertFalse(writes.contains(""));
        binding("input", "client-set-input: draft replacement").submit(screen, "draft", draft);
        assertEquals("replacement", draft);
    }
}
