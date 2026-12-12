package com.techmonkey.stepper;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * A slab for a block that has none of its own. It's a normal slab in every way, so it mixes with
 * any other slab (see {@link MixedSlabs}); textures, mining and drops come from the base block.
 */
public class StepperSlabBlock extends SlabBlock implements StepperBlock {
    private final Block baseBlock;

    public StepperSlabBlock(Block baseBlock, Properties properties) {
        super(properties);
        this.baseBlock = baseBlock;
    }

    @Override
    public Block getBaseBlock() {
        return baseBlock;
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable("block.stepper.slab", baseBlock.getName());
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return baseBlock.defaultBlockState().getDestroyProgress(player, level, pos);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        List<ItemStack> drops = StepperBlock.drops(this, baseBlock, params);
        // Only reachable with commands: slabs placed together become a mixed slab instead.
        if (state.getValue(TYPE) == SlabType.DOUBLE) {
            drops.forEach(stack -> stack.setCount(stack.getCount() * 2));
        }
        return drops;
    }
}
