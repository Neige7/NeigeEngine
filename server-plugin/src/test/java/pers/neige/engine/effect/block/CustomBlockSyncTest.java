package pers.neige.engine.effect.block;

import pers.neige.engine.effect.PlayerAccessTest;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import lombok.NonNull;
import lombok.val;
import org.bukkit.configuration.MemoryConfiguration;
import org.junit.jupiter.api.Test;
import pers.neige.engine.effect.ClientLink;
import pers.neige.engine.common.nbt.NbtCompound;
import pers.neige.engine.common.network.BlockDig;
import pers.neige.engine.common.network.BlockModelSnapshot;
import pers.neige.engine.common.network.BlockSpeedSnapshot;
import pers.neige.engine.common.network.ClientCapabilities;
import pers.neige.engine.common.network.GuiPacket;
import pers.neige.engine.effect.block.CustomBlockIndex.Key;
import pers.neige.engine.effect.block.CustomBlockStore.Placement;
import pers.neige.engine.effect.block.CustomBlockSync.View;
import static org.junit.jupiter.api.Assertions.*;
import static pers.neige.engine.effect.block.CustomBlockSync.FULL;
import static pers.neige.engine.effect.block.CustomBlockSync.OVERLAY;
import static pers.neige.engine.effect.block.CustomBlockSync.SPEED;

class CustomBlockSyncTest {
    private static final int MODELS = ClientCapabilities.ITEM_MODELS;
    private static final int EXTRA = ClientCapabilities.CUSTOM_BLOCK_MODELS;
    private static final int FAST = ClientCapabilities.CUSTOM_BLOCK_SPEED;
    private static final int VISUALS = FULL | OVERLAY;

    private static @NonNull ClientLink link(int capabilities) {
        return new ClientLink("ready", "1.0.0", 0, capabilities);
    }

    private static @NonNull CustomBlockRules rules(String... names) throws IOException {
        val source = new MemoryConfiguration();
        for (val name : names.length == 0 ? new String[]{"plain", "overlay", "replacement"} : names) {
            val definition = source.createSection(name);
            definition.set("carrier", "STONE");
            definition.set("place.item-condition.material", "STONE");
            if (List.of("overlay", "replacement", "combined").contains(name)) definition.set("model", "crystal");
            if (name.equals("replacement") || name.equals("combined")) definition.set("replace", true);
            if (name.equals("plain")) definition.set("break.speed-multiplier", 1.0);
            if (name.equals("disabled")) definition.set("break.speed-multiplier", 0.0);
            if (name.equals("slow")) definition.set("break.speed-multiplier", 0.5);
            if (name.equals("combined")) definition.set("break.speed-multiplier", 2.0);
        }
        val presets = NbtCompound.fromMap(Map.of("crystal", Map.of("type", "model")));
        return CustomBlockRules.load(source, Map.of(), PlayerAccessTest.COMPILER, presets);
    }

    @Test
    void negotiationRequiresReadyAndBothCapabilityWords() {
        val all = MODELS | ClientCapabilities.BLOCK_REPLACEMENT;
        assertNull(View.create(new ClientLink("resource-error", "1.0.0", 0, all), EXTRA | FAST, "a", VISUALS | SPEED));
        assertNull(View.create(link(ClientCapabilities.BLOCK_REPLACEMENT), EXTRA, "a", VISUALS));
        assertNull(View.create(link(all | ClientCapabilities.REMAP), 0, "a", VISUALS));
        assertNull(View.create(link(all), ClientCapabilities.BLOCK_ANIMATION, "a", VISUALS));
        assertEquals(OVERLAY, View.create(link(MODELS), EXTRA, "a", VISUALS).channels);
        assertEquals(FULL, View.create(link(all), EXTRA, "b", VISUALS).channels);
    }

    @Test
    void negotiateSpeedOnlyForTheCurrentCatalogWithoutDependingOnModels() throws IOException {
        val both = link(MODELS | ClientCapabilities.BLOCK_REPLACEMENT);
        assertEquals(0, CustomBlockSync.configured(rules("plain")));
        assertNull(View.create(both, EXTRA | FAST, "off", 0));
        val speeds = CustomBlockSync.configured(rules("disabled"));
        assertEquals(SPEED, speeds);
        assertNull(View.create(both, 7, "old", speeds));
        assertNull(View.create(link(3), FAST, "unused", CustomBlockSync.configured(rules())));
        val only = View.create(link(3), EXTRA | FAST, "current", speeds);
        assertEquals(SPEED, only.channels);
        assertEquals("current", only.speedRevision());
        val combined = CustomBlockSync.configured(rules("combined"));
        assertEquals(FULL | SPEED, combined);
        assertNull(View.create(both, EXTRA, "old", combined).speedRevision());
        assertEquals(SPEED, View.create(link(MODELS), EXTRA | FAST, "no-mask", combined).channels);
        assertEquals(combined, View.create(both, EXTRA | FAST, "new", combined).channels);
    }

    @Test
    void digIntentRequiresTheActiveSpeedViewAndItsRevision() throws IOException {
        val revision = UUID.randomUUID().toString();
        val view = View.create(link(3), FAST, revision, SPEED);
        val first = new BlockDig("minecraft:overworld", 1, 2, 3, UUID.randomUUID(), 1L, 0, BlockDig.Phase.HOLD, 0);
        val data = first.data().putString("revision", revision);
        val packet = GuiPacket.of("block-dig", "effects", data);
        assertEquals(first, BlockDig.readClient(view.dig(packet), first.dimension()));
        assertNull(View.create(link(MODELS), EXTRA, revision, VISUALS).dig(packet));
        assertNull(View.create(link(3), FAST, UUID.randomUUID().toString(), SPEED).dig(packet));
        assertNull(view.dig(GuiPacket.of("block-dig", "map", data)));
        assertNull(view.dig(GuiPacket.of("action", "effects", data)));
        assertNull(view.dig(GuiPacket.of("block-dig", "effects", first.data())));
        assertNull(view.dig(GuiPacket.of("block-dig", "effects", first.data().putInt("revision", 5))));
    }

    @Test
    void filterBeforeCappingAndKeepTheFirstVisibleInstanceInCoordinateOrder() throws IOException {
        val rules = rules();
        val placements = new ArrayList<Placement>();
        val overlay = UUID.randomUUID();
        placements.add(new Placement(-1, -5, 0, "unknown", UUID.randomUUID()));
        placements.add(new Placement(-1, -4, 0, "plain", UUID.randomUUID()));
        placements.add(new Placement(-1, -3, 0, "replacement", UUID.randomUUID()));
        placements.add(new Placement(-1, -2, 0, "overlay", overlay));
        placements.add(new Placement(-1, -1, 0, "overlay", overlay));
        for (int i = 0; i < 130; i++) placements.add(new Placement(-1, i, 0, "overlay", UUID.randomUUID()));
        val reads = new AtomicInteger();
        val selected = CustomBlockSync.entries(placements, rules, VISUALS, p -> reads.incrementAndGet() > 0);
        val full = selected.full();
        val partial = selected.overlay();
        assertEquals(129, reads.get());
        assertEquals(BlockModelSnapshot.MAX_ENTRIES, full.size());
        assertEquals(full.size(), partial.size());
        assertTrue(full.getFirst().replace());
        assertEquals(-3, full.getFirst().y());
        assertEquals(125, full.getLast().y());
        assertEquals(126, partial.getLast().y());
        assertEquals(new BlockModelSnapshot.Entry(-1, -2, 0, overlay, "crystal", false), partial.getFirst());
        assertTrue(partial.stream().noneMatch(BlockModelSnapshot.Entry::replace));
        assertTrue(CustomBlockSync.entries(placements, CustomBlockRules.EMPTY, FULL, p -> fail()).full().isEmpty());
        assertDoesNotThrow(() -> new BlockModelSnapshot("minecraft:overworld", -1, 0, 1L, full));
    }

    @Test
    void materialReadsStopWhenAllRequestedViewsHaveEnoughEntries() throws IOException {
        val rules = rules();
        val configured = CustomBlockSync.configured(rules);
        assertEquals(VISUALS, configured);
        val full = View.create(link(MODELS | ClientCapabilities.BLOCK_REPLACEMENT), EXTRA | FAST, "a", configured);
        val overlay = View.create(link(MODELS), EXTRA | FAST, "b", configured);
        assertEquals(FULL, full.channels);
        assertEquals(OVERLAY, overlay.channels);
        for (int size : new int[]{0, 128, 4096}) {
            val placements = new ArrayList<Placement>();
            for (int i = 0; i < size; i++) {
                placements.add(new Placement(i >> 8, i & 255, 0, "overlay", new UUID(0, i + 1)));
            }
            for (int mode : new int[]{full.channels, overlay.channels, full.channels | overlay.channels}) {
                val reads = new AtomicInteger();
                val visible = CustomBlockSync.entries(placements, rules, mode, p -> reads.incrementAndGet() > 0);
                int limit = Math.min(size, BlockModelSnapshot.MAX_ENTRIES);
                assertEquals(limit, reads.get());
                assertEquals((mode & FULL) == 0 ? 0 : limit, visible.full().size());
                assertEquals((mode & OVERLAY) == 0 ? 0 : limit, visible.overlay().size());
                assertTrue(visible.speed().isEmpty());
            }
            if (size == 4096) {
                val reads = new AtomicInteger();
                val partial = CustomBlockSync.entries(placements, rules, VISUALS, p -> reads.incrementAndGet() > 5);
                assertEquals(133, reads.get());
                assertEquals(128, partial.full().size());
                assertEquals(132, partial.full().getLast().y());
                assertEquals(partial.full(), partial.overlay());
            }
        }
    }

    @Test
    void failedCarrierNeverConsumesAnIdentityOrSlotAndLaterReadsRecheckIt() throws IOException {
        val rules = rules();
        val shared = UUID.randomUUID();
        val placements = List.of(
            new Placement(1, 0, 0, "replacement", shared),
            new Placement(1, 1, 0, "overlay", shared),
            new Placement(1, 2, 0, "overlay", shared),
            new Placement(1, 3, 0, "overlay", UUID.randomUUID()));
        val rejected = CustomBlockSync.entries(placements, rules, VISUALS, p -> p.y() >= 2);
        assertEquals(List.of(2, 3), rejected.full().stream().map(BlockModelSnapshot.Entry::y).toList());
        assertEquals(rejected.full(), rejected.overlay());
        val changed = CustomBlockSync.entries(placements, rules, VISUALS, p -> true);
        assertEquals(List.of(0, 3), changed.full().stream().map(BlockModelSnapshot.Entry::y).toList());
        assertEquals(List.of(1, 3), changed.overlay().stream().map(BlockModelSnapshot.Entry::y).toList());
        val onlyOverlay = CustomBlockSync.entries(placements, rules, OVERLAY, p -> {
            assertTrue(p.y() == 1 || p.y() == 3);
            return true;
        });
        assertEquals(changed.overlay(), onlyOverlay.overlay());
    }

    @Test
    void speedSelectionHasItsOwnLimitAndSharesCarrierReads() throws IOException {
        val rules = rules("plain", "combined", "disabled", "slow", "overlay");
        val placements = new ArrayList<Placement>();
        val first = UUID.randomUUID();
        placements.add(new Placement(1, -4, 0, "plain", UUID.randomUUID()));
        placements.add(new Placement(1, -3, 0, "slow", first));
        placements.add(new Placement(1, -2, 0, "disabled", first));
        placements.add(new Placement(1, -1, 0, "slow", first));
        for (int i = 0; i < 256; i++) placements.add(new Placement(1, i, 0, "combined", new UUID(1, i)));
        placements.add(new Placement(1, 256, 0, "overlay", UUID.randomUUID()));
        for (int channels : new int[]{0, FULL, OVERLAY, SPEED, FULL | SPEED, VISUALS | SPEED}) {
            val reads = new AtomicInteger();
            val selected = CustomBlockSync.entries(placements, rules, channels, p -> {
                reads.incrementAndGet();
                return p.y() != -3;
            });
            boolean speed = (channels & SPEED) != 0;
            boolean full = (channels & FULL) != 0;
            boolean overlay = (channels & OVERLAY) != 0;
            assertEquals((speed ? 130 : full ? 128 : 0) + (overlay ? 1 : 0), reads.get());
            assertEquals(speed, selected.overflow());
            assertEquals(overlay ? 1 : 0, selected.overlay().size());
            assertEquals(full ? 128 : 0, selected.full().size());
            assertEquals(speed ? 128 : 0, selected.speed().size());
            if (speed) {
                assertEquals(new BlockSpeedSnapshot.Entry(1, -2, 0, first), selected.speed().getFirst());
                assertEquals(126, selected.speed().getLast().y());
            }
            if (full) assertEquals(127, selected.full().getLast().y());
        }
    }

    @Test
    void speedCapCountsOnlyEligibleAndPresentPlacements() throws IOException {
        val rules = rules("slow", "overlay");
        val placements = new ArrayList<Placement>();
        for (int i = 0; i < 129; i++) placements.add(new Placement(0, i, 0, "slow", UUID.randomUUID()));
        placements.add(new Placement(0, 129, 0, "overlay", UUID.randomUUID()));
        placements.add(new Placement(0, 130, 0, "missing", UUID.randomUUID()));
        val reads = new AtomicInteger();
        val selected = CustomBlockSync.entries(placements, rules, SPEED, p -> {
            reads.incrementAndGet();
            return p.y() > 0;
        });
        assertEquals(129, reads.get());
        assertEquals(BlockSpeedSnapshot.MAX_ENTRIES, selected.speed().size());
        assertFalse(selected.overflow());
        assertEquals(1, selected.speed().getFirst().y());
        assertDoesNotThrow(() -> new BlockSpeedSnapshot("minecraft:overworld", 0, 0, 1L, selected.speed()));
    }

    @Test
    void countModelSendsForPlainChangesOverflowAndRefill() throws IOException {
        val rules = rules();
        val view = View.create(link(MODELS | ClientCapabilities.BLOCK_REPLACEMENT), EXTRA, "a", FULL);
        val world = UUID.randomUUID();
        val placed = new ArrayList<Placement>();
        val decisions = new ArrayList<Integer>();
        Supplier<List<BlockModelSnapshot.Entry>> update = () -> {
            val selected = CustomBlockSync.entries(placed, rules, view.channels, p -> true).full();
            decisions.add(view.display(world, 0, selected.isEmpty() ? 0 : FULL, k -> true));
            return selected;
        };
        placed.add(new Placement(0, -1, 0, "plain", UUID.randomUUID()));
        assertTrue(update.get().isEmpty());
        for (int y = 0; y < 128; y++) placed.add(new Placement(0, y, 0, "replacement", UUID.randomUUID()));
        val full = update.get();
        assertEquals(128, full.size());
        placed.removeFirst(); // Removing a stone without a model does not change any entry.
        assertEquals(full, update.get());
        placed.add(new Placement(0, 128, 0, "replacement", UUID.randomUUID()));
        assertEquals(full, update.get());
        val overflow = new Placement(0, 128, 0, "replacement", UUID.randomUUID());
        placed.set(128, overflow);
        assertEquals(full, update.get());
        assertEquals(List.of(0, FULL, FULL, FULL, FULL), decisions);

        decisions.clear();
        placed.removeFirst();
        assertEquals(overflow.instanceId(), update.get().getLast().instanceId());
        val replacement = new Placement(0, 1, 0, "replacement", UUID.randomUUID());
        placed.set(0, replacement);
        assertEquals(replacement.instanceId(), update.get().getFirst().instanceId());
        placed.clear();
        assertTrue(update.get().isEmpty());
        assertTrue(update.get().isEmpty());
        assertEquals(List.of(FULL, FULL, FULL, 0), decisions);
    }

    @Test
    void aResentChunkCanWithdrawModelsOnlyForItsOwnWorldAndViewer() {
        val view = View.create(link(MODELS), EXTRA, "first", VISUALS);
        val other = View.create(link(MODELS), EXTRA, "other", VISUALS);
        val world = UUID.randomUUID();
        assertEquals(0, view.display(world, -4, OVERLAY, key -> false));
        assertEquals(0, view.display(world, -4, 0, key -> true));
        assertEquals(OVERLAY, view.display(world, -4, OVERLAY, key -> true));
        assertEquals(OVERLAY, view.display(world, -4, OVERLAY, key -> true));
        assertFalse(other.needsClear(world, -4));
        assertFalse(view.needsClear(UUID.randomUUID(), -4));
        assertTrue(view.needsClear(world, -4));
        assertEquals(0, view.display(world, -4, 0, key -> false));
        assertEquals(OVERLAY, view.display(world, -4, 0, key -> true));
        assertEquals(0, view.display(world, -4, 0, key -> true));
        assertEquals(OVERLAY, view.display(world, -4, OVERLAY, key -> true));
        assertEquals(0, view.display(UUID.randomUUID(), -4, 0, key -> true));
        assertFalse(view.needsClear(world, -4));
    }

    @Test
    void withdrawalAndResendAreIndependentForEachNegotiatedChannel() {
        val world = UUID.randomUUID();
        val view = View.create(link(MODELS), EXTRA | FAST, "both", VISUALS | SPEED);
        val both = OVERLAY | SPEED;
        assertEquals(both, view.display(world, 1, FULL | both, k -> true));
        assertEquals(both, view.display(world, 1, SPEED, k -> true));
        assertEquals(SPEED, view.display(world, 1, SPEED, k -> true));
        assertEquals(both, view.display(world, 1, OVERLAY, k -> true));
        assertEquals(OVERLAY, view.display(world, 1, 0, k -> true));
        assertEquals(0, view.display(world, 1, 0, k -> true));
        assertEquals(SPEED, view.display(world, 2, SPEED, k -> true));
        assertEquals(0, view.display(world, 2, 0, k -> false));
        assertEquals(SPEED, view.display(world, 2, 0, k -> true));
        val legacy = View.create(link(MODELS), EXTRA, "reloaded", VISUALS | SPEED);
        assertEquals(0, legacy.display(world, 1, SPEED, k -> true));
        assertEquals(OVERLAY, legacy.display(world, 2, both, k -> true));
    }

    @Test
    void travellingPrunesDepartedViewsWithoutLosingStillVisibleOnes() {
        val view = View.create(link(MODELS), EXTRA, "a", VISUALS);
        val world = UUID.randomUUID();
        for (int i = 0; i < 1024; i++) {
            val here = i;
            assertEquals(OVERLAY, view.display(world, i, OVERLAY, key -> key == 0 || key == here));
        }
        assertTrue(view.needsClear(world, 0));
        assertFalse(view.needsClear(world, 1));
        assertTrue(view.needsClear(world, 1023));
    }

    @Test
    void delayedCallbacksCannotOutliveANewerLocalOrQueuedCapture() {
        val view = View.create(link(MODELS), EXTRA, "a", VISUALS);
        val first = new Key(UUID.randomUUID(), -2, 3);
        val other = new Key(UUID.randomUUID(), -2, 3);
        assertFalse(view.publish(first, 1L, false));
        assertFalse(view.publish(other, 2L, false));
        assertFalse(view.publish(first, 3L, false));
        assertFalse(view.take(first, 1L));
        assertTrue(view.take(first, 3L));
        assertFalse(view.take(first, 3L));
        assertFalse(view.publish(first, 4L, false));
        assertTrue(view.publish(first, 5L, true));
        assertFalse(view.take(first, 4L));
        assertTrue(view.take(other, 2L));
    }
}
