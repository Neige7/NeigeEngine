package pers.neige.engine.client.mixin;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SkullBlock;
import net.minecraft.world.level.block.entity.SkullBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;
import pers.neige.engine.client.effect.block.SkullModels;

@Mixin(SkullBlock.class)
abstract class SkullOutlineMixin {
    @Inject(method = "m_5940_", remap = false, at = @At("HEAD"), cancellable = true)
    private void neigeengine$outline(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context,
                                     CallbackInfoReturnable<VoxelShape> ci) {
        if (!(level instanceof ClientLevel) || !state.is(Blocks.PLAYER_HEAD)
                || !(level.getBlockEntity(pos) instanceof SkullBlockEntity skull)) return;
        var def = SkullModels.lookup(skull);
        if (def != null) ci.setReturnValue(def.shape(state.getValue(SkullBlock.ROTATION)));
    }
}
