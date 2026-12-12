package com.techmonkey.stepper;

import java.util.List;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;

/**
 * Full-size stairs for a block that has none of its own (End Stone Stairs, Glass Stairs, modded
 * blocks). Vanilla stair shape and behavior; textures, mining and drops come from the base block.
 */
public class StepperStairBlock extends StairBlock implements StepperBlock {
    private final Block baseBlock;

    public StepperStairBlock(Block baseBlock, Properties properties) {
        super(baseBlock.defaultBlockState(), properties);
        this.baseBlock = baseBlock;
    }

    @Override
    public Block getBaseBlock() {
        return baseBlock;
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable("block.stepper.stairs", baseBlock.getName());
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        return baseBlock.defaultBlockState().getDestroyProgress(player, level, pos);
    }

    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        return StepperBlock.drops(this, baseBlock, params);
    }
}
