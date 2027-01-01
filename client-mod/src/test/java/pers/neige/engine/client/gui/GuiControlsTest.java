package pers.neige.engine.client.gui;

import java.lang.reflect.Proxy;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import lombok.val;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import pers.neige.engine.client.action.ActionContext;
import pers.neige.engine.client.action.ActionManager;
import pers.neige.engine.client.action.ActionResult;
import pers.neige.engine.client.action.impl.PostAction;
import pers.neige.engine.client.effect.input.KeySession;
import pers.neige.engine.client.resource.GuiTemplateCache;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.resource.ResourceHash;
import static org.junit.jupiter.api.Assertions.*;

class GuiControlsTest {
    @Test void sdlButtonsChooseOneExistingActionWithoutFallthrough() {
        val manager = new ActionManager();
        val session = new KeySession("test");
        val seen = new ArrayList<String>();
        manager.registerSync("capture", (context, content) -> {
            seen.add(context.actionId() + "/" + content);
            return ActionResult.SUCCESS;
        });
        val actions = Map.of(
            "click", manager.compileObjects(List.of("capture: <gui::button>/<gui::shift>")),
            "middle", manager.compileObjects(List.of("capture: <gui::button>/<gui::shift>")),
            "right", manager.compileObjects(List.of("capture: <gui::button>/<gui::shift>")));
        for (int button : new int[]{1, 2, 3}) {
            GuiControls.runPress(manager, session, "part", actions, GuiControls.action(button), button == 2);
        }
        assertEquals(List.of("click/left/false", "middle/middle/true", "right/right/false"), seen);
        for (int extra : new int[]{-1, 0, 4, 5, 8}) assertNull(GuiControls.action(extra));
    }

    @Test void postNodesBelongToOnePressEvenAcrossCallbacks() {
        val manager = new ActionManager();
        val session = new KeySession("test");
        val first = ActionContext.press(session, "preview", "right", true);
        val second = ActionContext.press(session, "preview", "click", false);
        val params = "<gui::button>|<gui::shift>";
        assertEquals("left|false", manager.parseNode(params, second));
        assertEquals("right|true", manager.parseNode(params, first.copy().withSync(false).withValue("x")));
        assertEquals("|", manager.parseNode(params, new ActionContext(session, null, "open", "")));
        session.evaluatorVariables().put("summary", params);
        assertEquals("right|true", manager.parseNode("<summary>", first));
        assertEquals("left|false", manager.parseNode("<summary>", second));
        assertTrue(session.evaluatorGlobal().isEmpty());
        assertTrue(session.evaluatorSectionCache().isEmpty());
    }

    @Test void nestedShiftLookupUsesTheCurrentPressWithoutScripts() {
        val manager = new ActionManager();
        val session = new KeySession("test");
        val sections = Map.of("gesture-left", "<gesture-left-<gui::shift>>",
            "gesture-left-true", "2", "gesture-left-false", "0");
        val screen = (ClientGuiSession) Proxy.newProxyInstance(ClientGuiSession.class.getClassLoader(),
            new Class<?>[]{ClientGuiSession.class}, (proxy, method, args) ->
                method.getName().equals("evaluatorSections") ? sections : method.invoke(session, args));
        val actions = Map.of(
            "click", manager.compileObjects(List.of("client-set-variable: status <gui::button>/<gui::shift>/<gesture-left>")),
            "right", manager.compileObjects(List.of("client-set-variable: status <gui::button>/<gui::shift>")));
        for (boolean shift : new boolean[]{false, true, false}) {
            GuiControls.runPress(manager, screen, "caption", actions, "click", shift);
            assertEquals(shift ? "left/true/2" : "left/false/0", session.resolveClientValue("status"));
            GuiControls.runPress(manager, screen, "caption", actions, "right", shift);
            assertEquals("right/" + shift, session.resolveClientValue("status"));
        }
        assertTrue(session.evaluatorSectionCache().isEmpty());
    }

    @Test void middleReplyDisplaysTheOriginalPressAfterAnotherClick() {
        val manager = new ActionManager();
        val session = new KeySession("test");
        val post = assertInstanceOf(PostAction.class, manager.compile(Map.of(
            "type", "post", "channel", "preview",
            "input", Map.of("button", "<gui::button>", "shift", "<gui::shift>"),
            "handler", "client-set-variable: status <gui::button>/<gui::shift>/<output::result>")));
        for (boolean shift : new boolean[]{false, true}) {
            val press = ActionContext.press(session, "caption", "middle", shift);
            assertEquals("middle", manager.parseNode((String) post.getInput().get("button"), press));
            assertEquals(Boolean.toString(shift), manager.parseNode((String) post.getInput().get("shift"), press));
            val other = ActionContext.press(session, "caption", "click", !shift);
            assertEquals("left", manager.parseNode("<gui::button>", other));
            // Supply a fixed reply without opening a network connection.
            press.global().put("output", Map.of("result", "ok"));
            assertEquals(ActionResult.SUCCESS, post.getHandler().evalAsyncSafe(press.withSync(true)).join());
            assertEquals("middle/" + shift + "/ok", session.resolveClientValue("status"));
        }
    }

    @Test void middleRequiresAnExplicitOrdinaryBinding() {
        for (val type : List.of("slot", "checkbox", "input", "textbox", "textarea", "scroll")) {
            assertFalse(GuiControls.acceptsMiddle(type, true));
        }
        for (val type : List.of("label", "button", "texture", "canvas", "item")) {
            assertFalse(GuiControls.acceptsMiddle(type, false));
            assertTrue(GuiControls.acceptsMiddle(type, true));
        }
    }

    @Test void extraCloseKeyYieldsToFocusAndGestures() {
        val key = "key.keyboard.e";
        assertTrue(GuiControls.closes(key, key, false, false));
        assertFalse(GuiControls.closes(key, key, true, false));
        assertFalse(GuiControls.closes(key, key, false, true));
        assertFalse(GuiControls.closes(key, "key.keyboard.q", false, false));
        for (val invalid : List.of("", "e", "key.mouse.left", "key.keyboard.unknown")) {
            assertFalse(GuiControls.closes(invalid, invalid, false, false));
        }
    }

    @Test void fullAndCachedOpensPreserveRootOptions(@TempDir java.nio.file.Path dir) throws Exception {
        val cache = new GuiTemplateCache(dir);
        val bytes = NbtCodec.encode(new NbtCompound().putString("id", "menu").putString("version", "1")
            .putBoolean("backdrop", false).putString("close-key", "key.keyboard.e"));
        val hash = ResourceHash.sha256(bytes);
        for (val packet : List.of(new NbtCompound().putByteArray("definition", bytes), new NbtCompound())) {
            val gui = cache.open(packet.putString("definition-hash", hash).putString("session", "current"));
            assertEquals("current", gui.sessionId());
            assertFalse(gui.isBackdrop());
            assertEquals("key.keyboard.e", gui.getCloseKey());
        }
    }
}
