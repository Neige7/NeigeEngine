package pers.neige.engine.client.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import org.spongepowered.asm.mixin.Mixin;
import pers.neige.engine.client.effect.block.SkullModels;

/** Forge performs frustum culling on the block entity before calling the renderer. */
@Mixin(SkullBlockEntity.class)
abstract class SkullBoundsMixin extends BlockEntity {
    protected SkullBoundsMixin(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
    }

    @Override public AABB getRenderBoundingBox() {
        var skull = (SkullBlockEntity)(Object)this;
        var def = SkullModels.lookup(skull);
        return def == null ? super.getRenderBoundingBox()
            : new AABB(skull.getBlockPos()).inflate(def.forceRender() ? def.range() : 8);
    }
}
