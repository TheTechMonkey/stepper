package com.techmonkey.stepper.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;

/** Which block a stair was made from, to tell which blocks already have stairs. */
@Mixin(StairBlock.class)
public interface StairBlockAccessor {
    @Accessor("base")
    Block stepper$getBase();
}
