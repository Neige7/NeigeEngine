package pers.neige.engine.common;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;
import pers.neige.engine.common.gui.GuiComponentData;
import pers.neige.engine.common.gui.GuiData;
import pers.neige.engine.common.gui.GuiOverlayData;
import pers.neige.engine.common.gui.GuiRefreshData;
import pers.neige.engine.common.gui.GuiSlotData;
import pers.neige.engine.common.gui.GuiTargetData;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.common.nbt.NbtCodec;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.resource.ResourceDescriptor;
import pers.neige.engine.common.resource.ResourceManifest;
import pers.neige.engine.common.resource.ResourcePackage;

class GuiWireTest {
    @Test
    void itemPreviewsUseOnlyOptionalVersionOneValues() throws Exception {
        var old = new GuiComponentData("icon", "", "item", Map.of("item", "minecraft:book"), Map.of());
        var preview = new GuiComponentData("preview", "", "item",
            Map.of("item-stack", "<preview>", "show-tooltip", true, "swallow", false), List.of(), Map.of());
        var inventory = new GuiComponentData("owned", "", "item", Map.of("inventory-slot", 0), Map.of());
        var gui = new GuiData("test", "预览", 320, 180, 0xCC202020, Map.of(), Map.of(),
            List.of(old, preview, inventory), null);
        var tag = NbtCodec.decode(NbtCodec.encode(gui.toNbt()));
        assertEquals("1", tag.getString("version", ""));
        var components = GuiData.fromNbt(tag).components();
        assertEquals(Map.of("item", "minecraft:book"), components.get(0).values());
        assertNull(components.get(0).value("item-stack"));
        assertNull(components.get(0).value("show-tooltip"));
        assertEquals(preview.values(), components.get(1).values());
        assertTrue(components.get(1).serverActionsDeclared());
        assertTrue(components.get(1).serverActions().isEmpty());
        assertEquals(0, components.get(2).value("inventory-slot"));
        // A reader which only asks for the original material/count sees no forged slot.
        for (var item : components.subList(1, 3)) {
            assertEquals("minecraft:air", item.value("item"));
            assertEquals(1, item.value("count"));
            assertEquals("", item.value("identifier"));
        }
    }

    @Test
    void titleFontIsOptionalAndIndependentOfTitleText() throws Exception {
        NbtCompound tag = new NbtCompound().putString("id", "terminal").putString("title", "A中A");
        GuiData original = GuiData.fromNbt(tag);
        assertNull(original.getTitleFont());
        assertFalse(original.toNbt().contains("title-font"));
        tag.putString("title-font", "neigeengine:terminal");
        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(GuiData.fromNbt(tag).toNbt())));
        assertEquals("A中A", decoded.title());
        assertEquals("neigeengine:terminal", decoded.getTitleFont());
    }

    @Test
    void nativeReplacementIsOptInAndOlderClientsIgnoreItsWireTarget() {
        for (String kind : List.of("chat", "furnace", "death", "loading", "hotbar")) {
            GuiTargetData overlay = new GuiTargetData(kind, "", "contains", 0);
            assertEquals(kind, overlay.toNbt().getString("type", ""));
            assertFalse(GuiTargetData.fromNbt(overlay.toNbt()).replace());
            GuiTargetData replacement = new GuiTargetData(true, kind, "sample", "exact", 42, true);
            assertEquals("replace-" + kind, replacement.toNbt().getString("type", ""));
            assertEquals(replacement, GuiTargetData.fromNbt(replacement.toNbt()));
        }
        assertFalse(new GuiTargetData(true, "tab", "", "contains", 0, true).replace());
        GuiTargetData unknown = new GuiTargetData("replace-esc", "", "contains", 0);
        assertEquals(unknown, GuiTargetData.fromNbt(unknown.toNbt()));
    }

    @Test
    void removesDefaultsAndRoundTripsGuiData() throws Exception {
        Map<String, Object> values = new LinkedHashMap<>();
        values.put("x", 0);
        values.put("y", 20);
        values.put("text", "hello");
        values.put("color", 0xFFFFFF);
        values.put("end-color", 0xFFFFFF);
        values.put("loop", true);
        GuiComponentData component = new GuiComponentData("label", "", "label", values, Map.of());
        GuiData gui = new GuiData("test", "test", 320, 180, 0xCC202020,
            Map.of("status", "ready"), Map.of(), List.of(component), null);

        NbtCompound tag = gui.toNbt();
        assertFalse(tag.contains("width"));
        assertFalse(tag.getList("components").values().isEmpty());
        assertFalse(NbtCodec.encode(tag).length > 300);

        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(tag)));
        assertEquals("test", decoded.id());
        assertEquals("hello", decoded.components().get(0).value("text"));
        assertEquals(0, decoded.components().get(0).value("x"));
        assertNull(decoded.overlay());
    }

    @Test
    void packetUsesNbtDataAndSupportsCompressionHelpers() throws Exception {
        NbtCompound tag = new NbtCompound().putString("action", "click").putString("value", "ok");
        GuiPacket packet = GuiPacket.of("action", "test", tag);
        GuiPacket decoded = GuiPacket.decode(packet.encode());
        assertEquals("action", decoded.kind());
        assertEquals("click", decoded.tag().getString("action", ""));
        assertEquals("ok", NbtCodec.decodeCompressed(NbtCodec.encodeCompressed(tag)).getString("value", ""));
    }

    @Test
    void mappedSlotStateRoundTripsAndEmptyStateStaysCompact() throws Exception {
        GuiSlotData mapped = new GuiSlotData("storage:agent:0", "minecraft:diamond", 32);
        GuiData gui = new GuiData("slots", "slots", 320, 180, 0xCC202020, Map.of(), Map.of(),
            List.of(), null, Map.of("mapped-slot", mapped));

        NbtCompound tag = gui.toNbt();
        assertTrue(tag.getCompound("slots").getCompound("mapped-slot")
            .contains("item"));
        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(tag)));
        assertEquals(mapped, decoded.slotStates().get("mapped-slot"));

        GuiSlotData empty = new GuiSlotData("player_main_hand", "minecraft:air", 0);
        assertFalse(empty.toNbt().contains("item"));
        assertEquals(0, GuiSlotData.fromNbt(empty.toNbt()).count());
    }

    @Test
    void tooltipMappingCarriesGuiDefinitionWithoutDefaults() throws Exception {
        GuiComponentData label = new GuiComponentData("name", "", "label",
            Map.of("text", "<tooltip-name>", "x", 8, "y", 8), Map.of());
        GuiData tooltip = new GuiData("item-tooltip", "Tooltip", 190, 72, 0xCC202020,
            Map.of("description", "custom"), Map.of(), List.of(label), null);
        NbtCompound mappings = new NbtCompound().putCompound("minecraft:diamond", tooltip.toNbt());
        NbtCompound packet = new NbtCompound().putCompound("mappings", mappings);

        NbtCompound decodedPacket = NbtCodec.decode(NbtCodec.encode(packet));
        GuiData decoded = GuiData.fromNbt(decodedPacket.getCompound("mappings")
            .getCompound("minecraft:diamond"));
        assertEquals("item-tooltip", decoded.id());
        assertEquals("<tooltip-name>", decoded.components().get(0).value("text"));
        assertTrue(decoded.toNbt().contains("width"));
    }

    @Test
    void interfaceTargetAndRefreshPolicyRoundTrip() throws Exception {
        GuiData gui = new GuiData("inventory", "Inventory", 320, 180, 0xCC202020,
            Map.of(), Map.of(), List.of(), null, Map.of(),
            new GuiTargetData(true, "chest", "Reward", "contains", 4),
            new GuiRefreshData("frame-cooldown", 3, 5));
        NbtCompound tag = gui.toNbt();
        assertEquals("chest", tag.getCompound("target").getString("type", ""));
        assertEquals("frame-cooldown", tag.getCompound("refresh").getString("mode", ""));
        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(tag)));
        assertEquals(gui.target(), decoded.target());
        assertEquals(gui.refresh(), decoded.refresh());
    }

    @Test
    void componentRefreshPolicyIsIndependentAndCompact() throws Exception {
        GuiComponentData component = new GuiComponentData("fast", "", "label",
            Map.of("text", "value"), List.of(), Map.of(),
            new GuiRefreshData("frame-cooldown", 3, 2));
        NbtCompound tag = component.toNbt();
        assertEquals("frame-cooldown", tag.getCompound("refresh").getString("mode", ""));
        GuiComponentData decoded = GuiComponentData.fromNbt(
            NbtCodec.decode(NbtCodec.encode(tag)));
        assertEquals(component.refresh(), decoded.refresh());
        GuiComponentData fast = new GuiComponentData("fast", "", "label", Map.of(),
            List.of(), Map.of(), GuiRefreshData.DEFAULT);
        GuiComponentData inherited = new GuiComponentData("slow", "", "label", Map.of(), Map.of());
        assertEquals(GuiRefreshData.DEFAULT, GuiComponentData.fromNbt(
            NbtCodec.decode(NbtCodec.encode(fast.toNbt()))).refresh());
        assertNull(GuiComponentData.fromNbt(inherited.toNbt()).refresh());
    }

    @Test
    void screenActionsAndInstanceSurviveTheWire() throws Exception {
        NbtCompound tag = new NbtCompound().putString("id", "screen").putString("session", "first")
            .putCompound("client-actions", NbtCompound.fromMap(Map.of("open", List.of("client-record: on"))));
        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(GuiData.fromNbt(tag).toNbt())));
        assertEquals("first", decoded.sessionId());
        assertEquals(List.of("client-record: on"), decoded.getClientActions().get("open"));
    }

    @Test
    void postRequestAndResponseMapsRoundTrip() throws Exception {
        NbtCompound request = new NbtCompound()
            .putString("request-id", "request-1")
            .putString("channel", "test_channel")
            .putCompound("input", NbtCompound.fromMap(Map.of("name", "test")));
        GuiPacket requestPacket = GuiPacket.of("post", "post", request);
        NbtCompound decodedRequest = GuiPacket.decode(requestPacket.encode()).tag();
        assertEquals("test", decodedRequest.getCompound("input").getString("name", ""));

        NbtCompound response = new NbtCompound()
            .putString("request-id", "request-1")
            .putCompound("output", NbtCompound.fromMap(Map.of("result", "1")));
        GuiPacket responsePacket = GuiPacket.of("post-response", "post", response);
        assertEquals("1", GuiPacket.decode(responsePacket.encode()).tag()
            .getCompound("output").getString("result", ""));
    }

    @Test
    void separatesServerActionKeysFromClientActions() throws Exception {
        GuiComponentData component = new GuiComponentData("button", "", "button", Map.of(),
            List.of("click"), Map.of("hover", List.of("client-record")));
        GuiComponentData clientOnly = new GuiComponentData("local", "", "button", Map.of(),
            List.of(), Map.of("click", List.of("client-record")));
        GuiData gui = new GuiData("actions", "actions", 320, 180, 0xCC202020,
            Map.of(), Map.of(), List.of(component, clientOnly), null);

        GuiData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(gui.toNbt())));
        assertTrue(decoded.components().get(0).serverActionsDeclared());
        assertEquals(List.of("click"), decoded.components().get(0).serverActions());
        assertTrue(decoded.components().get(1).serverActionsDeclared());
        assertTrue(decoded.components().get(1).serverActions().isEmpty());
        assertEquals(List.of("client-record"), decoded.components().get(1).clientActions().get("click"));
    }

    @Test
    void overlayPlacementRoundTripsBindingOffsetAndOrientation() throws Exception {
        GuiOverlayData overlay = new GuiOverlayData("world", 0, 0, 42,
            10, 20, 30, 1, 2, 3, 0, true, 2, 8, false,
            "entity", "relative", "fixed", 90, 15);
        GuiData gui = new GuiData("world", "world", 320, 180, 0, Map.of(), Map.of(),
            List.of(), overlay);
        GuiOverlayData decoded = GuiData.fromNbt(NbtCodec.decode(NbtCodec.encode(gui.toNbt()))).overlay();
        assertEquals(overlay, decoded);
        assertEquals("entity", gui.toNbt().getCompound("overlay").getString("binding", ""));
        assertEquals("relative", gui.toNbt().getCompound("overlay").getString("offset-mode", ""));
        assertEquals("fixed", gui.toNbt().getCompound("overlay").getString("orientation", ""));
    }

    @Test
    void normalizedRecordsKeepNullableConstructorCompatibility() {
        GuiRefreshData refresh = new GuiRefreshData(null, 0, 0);
        assertEquals("frame", refresh.mode());
        assertEquals("", new GuiSlotData(null, null, -1).identifier());
        assertEquals("minecraft:air", new GuiSlotData(null, null, -1).item());
        GuiPacket packet = new GuiPacket(null, null, null);
        assertEquals("", packet.kind());
        assertEquals("", packet.guiId());
        assertEquals(0, packet.data().length);

        GuiTargetData target = new GuiTargetData(true, null, null, null, 0);
        assertFalse(target.active());
        GuiOverlayData overlay = new GuiOverlayData(null, 0, 0, -1,
            0, 0, 0, 0, 0, 0, 0, false, 1, 5, true,
            null, null, null, 0, 0);
        assertEquals("world", overlay.type());
        assertEquals("location", overlay.binding());
        assertEquals("absolute", overlay.offsetMode());
        assertEquals("face-player", overlay.orientation());
        assertEquals("", new ResourceDescriptor(null, null, -1, null, null).path());
        assertEquals("", new ResourcePackage(null, null, null, -1, -1).id());
        assertTrue(new ResourceManifest(null, null).resources().isEmpty());
    }
}
