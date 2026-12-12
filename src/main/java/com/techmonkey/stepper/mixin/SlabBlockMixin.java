package com.techmonkey.stepper.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;

import com.techmonkey.stepper.MixedSlabs;

/**
 * Lets any slab go into the empty half of any other slab, and makes the result a mixed slab
 * (two independent halves) instead of vanilla's double slab.
 */
@Mixin(SlabBlock.class)
public class SlabBlockMixin {
    /** Same rules as vanilla for which click fills the other half, but for any slab item. */
    @Inject(method = "canBeReplaced", at = @At("HEAD"), cancellable = true)
    private void stepper$anySlabFillsTheOtherHalf(BlockState state, BlockPlaceContext context, CallbackInfoReturnable<Boolean> cir) {
        if (!MixedSlabs.isSingleSlab(state)
                || !(context.getItemInHand().getItem() instanceof BlockItem blockItem)
                || !(blockItem.getBlock() instanceof SlabBlock)) {
            return;
        }
        if (!context.replacingClickedOnBlock()) {
            cir.setReturnValue(true);
            return;
        }
        BlockPos pos = context.getClickedPos();
        boolean clickedUpperHalf = context.getClickLocation().y - pos.getY() > 0.5;
        Direction clickedFace = context.getClickedFace();
        if (state.getValue(SlabBlock.TYPE) == SlabType.BOTTOM) {
            cir.setReturnValue(clickedFace == Direction.UP || clickedUpperHalf && clickedFace.getAxis().isHorizontal());
        } else {
            cir.setReturnValue(clickedFace == Direction.DOWN || !clickedUpperHalf && clickedFace.getAxis().isHorizontal());
        }
    }

    @Inject(method = "getStateForPlacement", at = @At("HEAD"), cancellable = true)
    private void stepper$mixWithTheExistingSlab(BlockPlaceContext context, CallbackInfoReturnable<BlockState> cir) {
        BlockState existing = context.getLevel().getBlockState(context.getClickedPos());
        if (MixedSlabs.isSingleSlab(existing)) {
            cir.setReturnValue(MixedSlabs.startMix(context.getLevel(), context.getClickedPos(), existing, (SlabBlock) (Object) this));
        }
    }
}
