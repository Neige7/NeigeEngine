package pers.neige.engine.effect.block;

import java.util.UUID;
import lombok.NonNull;
import lombok.val;
import org.bukkit.inventory.ItemStack;
import org.jetbrains.annotations.Nullable;
import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class CustomBlockManagerTest {
    private final @NonNull UUID world = UUID.randomUUID();
    private final @NonNull UUID instance = UUID.randomUUID();
    private final @NonNull Tool tool = new Tool(4);
    private final @NonNull CustomBlockManager.Dig dig = new CustomBlockManager.Dig(world, -1, -16, 16, instance, 2, tool, null);

    @Test
    void anAbortOrDelayedBreakMustTargetTheSameWorldAndExactPosition() {
        assertTrue(dig.targets(world, -1, -16, 16));
        assertFalse(dig.targets(UUID.randomUUID(), -1, -16, 16));
        assertFalse(dig.targets(world, 15, -16, 16));
        assertFalse(dig.targets(world, -1, 1008, 16));
        assertFalse(dig.targets(world, -1, -16, 0));
    }

    @Test
    void replacingTheSameStoneOrChangingHotbarSlotsInvalidatesTheAttempt() {
        assertTrue(dig.matches(instance, 2, new Tool(4), null));
        assertFalse(dig.matches(UUID.randomUUID(), 2, tool, null));
        assertFalse(dig.matches(instance, 3, tool, null));
    }

    @Test
    void aLiveInventoryMirrorCannotMutateTheCapturedTool() {
        val original = tool.clone();
        tool.damage++;
        assertFalse(dig.matches(instance, 2, tool, null));
        assertTrue(dig.matches(instance, 2, original, null));
    }

    @Test
    void aDelayedVanillaBreakCannotBorrowANewPlacementAtTheSamePosition() {
        val batch = new CustomBlockManager.Batch(CustomBlockRules.EMPTY);
        val replacement = new CustomBlockManager.Dig(world, -1, -16, 16, UUID.randomUUID(), 2, tool, null);
        assertTrue(batch.begin(1, dig, false, true));
        assertTrue(batch.begin(2, replacement, false, true));
        assertFalse(batch.begin(1, replacement, true, true));
        assertNull(batch.digging().get(1));
        assertSame(replacement, batch.digging().get(2));
        assertTrue(batch.begin(1, replacement, false, true));
        assertSame(replacement, batch.digging().get(1));
    }

    @Test
    void changingToCreativeOrClickingOutsideTheBorderCannotAuthorizeADelayedBreak() {
        val batch = new CustomBlockManager.Batch(CustomBlockRules.EMPTY);
        val click = new CustomBlockManager.Dig(world, -1, -16, 16, UUID.randomUUID(), 2, tool, 501);
        assertFalse(dig.matches(instance, 2, tool, 501));
        assertTrue(batch.begin(1, dig, false, true));
        assertFalse(batch.begin(1, click, true, true));
        assertNull(batch.take(1, world, -1, -16, 16));
        assertFalse(batch.begin(1, click, false, false));
        assertNull(batch.take(1, world, -1, -16, 16));
    }

    @Test
    void creativeOnlyConsumesOneMatchingClickInItsOriginalTick() {
        val batch = new CustomBlockManager.Batch(CustomBlockRules.EMPTY);
        val click = new CustomBlockManager.Dig(world, -1, -16, 16, instance, 2, tool, 501);
        assertTrue(batch.begin(1, click, false, true));
        assertNull(batch.take(2, world, -1, -16, 16));
        assertNull(batch.take(1, world, -1, -16, 17));
        assertSame(click, batch.take(1, world, -1, -16, 16));
        assertTrue(click.matches(instance, 2, tool, 501));
        assertFalse(click.matches(instance, 2, tool, 502));
        assertFalse(click.matches(instance, 2, tool, null));
        assertFalse(click.matches(UUID.randomUUID(), 2, tool, 501));
        assertNull(batch.take(1, world, -1, -16, 16));
    }

    // CraftItemStack mirrors live inventory contents. Model that mutability without starting Bukkit.
    private static final class Tool extends ItemStack {
        private int damage;

        private Tool(int damage) { this.damage = damage; }

        @Override
        public @NonNull Tool clone() { return new Tool(damage); }

        @Override
        public boolean equals(@Nullable Object other) { return other instanceof Tool stack && damage == stack.damage; }

        @Override
        public int hashCode() { return damage; }
    }
}
