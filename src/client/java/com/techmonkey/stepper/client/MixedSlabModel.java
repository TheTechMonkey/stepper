package com.techmonkey.stepper.client;

import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.resources.model.ModelBaker;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;

import net.fabricmc.fabric.api.client.renderer.v1.mesh.QuadEmitter;

import com.techmonkey.stepper.MixedSlabBlockEntity;

/**
 * Draws a mixed slab as its two halves, each with that slab's own model (vanilla, modded or
 * Stepper's), read from the block entity.
 */
public final class MixedSlabModel implements BlockStateModel {
    public record Unbaked() implements BlockStateModel.UnbakedRoot {
        @Override
        public BlockStateModel bake(BlockState state, ModelBaker baker) {
            return new MixedSlabModel();
        }

        @Override
        public Object visualEqualityGroup(BlockState state) {
            return this;
        }

        @Override
        public void resolveDependencies(Resolver resolver) {
        }
    }

    private static BlockStateModel modelOf(BlockState state) {
        return Minecraft.getInstance().getModelManager().getBlockStateModelSet().get(state);
    }

    private static MixedSlabBlockEntity.@Nullable Halves halves(BlockAndTintGetter level, BlockPos pos) {
        return level.getBlockEntityRenderData(pos) instanceof MixedSlabBlockEntity.Halves halves ? halves : null;
    }

    @Override
    public void emitQuads(QuadEmitter emitter, BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, Predicate<@Nullable Direction> cullTest) {
        MixedSlabBlockEntity.Halves halves = halves(level, pos);
        if (halves == null) {
            return;
        }
        modelOf(halves.bottom()).emitQuads(emitter, level, pos, halves.bottom(), random, cullTest);
        modelOf(halves.top()).emitQuads(emitter, level, pos, halves.top(), random, cullTest);
    }

    @Override
    public void collectParts(RandomSource random, List<BlockStateModelPart> parts) {
        // Everything is emitted through emitQuads (Fabric Renderer API).
    }

    @Override
    public Material.Baked particleMaterial() {
        return modelOf(Blocks.STONE.defaultBlockState()).particleMaterial();
    }

    @Override
    public Material.Baked particleMaterial(BlockAndTintGetter level, BlockPos pos, BlockState state) {
        MixedSlabBlockEntity.Halves halves = halves(level, pos);
        return halves == null ? particleMaterial() : modelOf(halves.bottom()).particleMaterial(level, pos, halves.bottom());
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags() {
        return 0;
    }

    @Override
    public @BakedQuad.MaterialFlags int materialFlags(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random) {
        MixedSlabBlockEntity.Halves halves = halves(level, pos);
        if (halves == null) {
            return 0;
        }
        return modelOf(halves.bottom()).materialFlags(level, pos, halves.bottom(), random)
                | modelOf(halves.top()).materialFlags(level, pos, halves.top(), random);
    }
}
