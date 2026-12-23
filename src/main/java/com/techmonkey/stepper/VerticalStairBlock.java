package com.techmonkey.stepper;

import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.world.level.block.Block;

/**
 * A full-size stair turned on its side: three quarters of a block, full height, filling both walls
 * of one corner. Corners, placement and waterlogging work exactly like {@link VerticalSmallStairBlock};
 * only the shape and name differ.
 */
public class VerticalStairBlock extends VerticalSmallStairBlock {
    public VerticalStairBlock(Block baseBlock, Properties properties) {
        super(baseBlock, properties);
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable("block.stepper.vertical_stairs", getBaseBlock().getName());
    }
}
