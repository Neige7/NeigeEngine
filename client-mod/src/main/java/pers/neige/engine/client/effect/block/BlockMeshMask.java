package pers.neige.engine.client.effect.block;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import lombok.NonNull;
import lombok.val;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.core.SectionPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.chunk.PalettedContainer;

/** Publish immutable, section-indexed entries. Render workers never traverse the live effects map. */
public final class BlockMeshMask {
    private static volatile @NonNull Map<Long, List<BlockMeshMask>> snapshot = Map.of();
    private final @NonNull LevelChunk owner;
    private final @NonNull BlockPos pos;
    private final @NonNull BlockState original;

    public BlockMeshMask(@NonNull LevelChunk owner, @NonNull BlockPos pos, @NonNull BlockState original) {
        this.owner = owner;
        this.pos = pos;
        this.original = original;
    }

    // The client thread is the sole writer. Include neighboring sections only at an edge.
    public void publish(boolean hide) {
        long key = SectionPos.asLong(pos);
        val entries = new ArrayList<>(snapshot.getOrDefault(key, List.of()));
        if (hide) entries.add(this);
        else if (!entries.remove(this)) return;
        val next = new HashMap<>(snapshot);
        if (entries.isEmpty()) next.remove(key);
        else next.put(key, List.copyOf(entries));
        snapshot = Map.copyOf(next);

        val level = Minecraft.getInstance().level;
        if (level == null || level != owner.getLevel()) return;
        int x = pos.getX(), y = pos.getY(), z = pos.getZ();
        level.setSectionRangeDirty((x - 1) >> 4, (y - 1) >> 4, (z - 1) >> 4,
            (x + 1) >> 4, (y + 1) >> 4, (z + 1) >> 4);
    }

    /** Called after vanilla cloned the section palette, before it is handed to the compiler. */
    public static void apply(@NonNull LevelChunk chunk, int index, @NonNull PalettedContainer<BlockState> copy) {
        val current = snapshot;
        if (current.isEmpty()) return;
        val pos = chunk.getPos();
        val entries = current.get(SectionPos.asLong(pos.x(), chunk.getSectionYFromSectionIndex(index), pos.z()));
        if (entries == null) return;
        for (val entry : entries) {
            if (entry.owner != chunk) continue;
            int x = entry.pos.getX() & 15, y = entry.pos.getY() & 15, z = entry.pos.getZ() & 15;
            if (copy.get(x, y, z) == entry.original) copy.set(x, y, z, Blocks.AIR.defaultBlockState());
        }
    }
}
