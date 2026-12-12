package com.techmonkey.stepper.client;

import com.mojang.serialization.MapCodec;
import org.joml.Matrix4fc;

import net.minecraft.client.renderer.item.ItemModel;

/**
 * Item model definition for a Stepper shape, wrapping the base block's own item model and cutting
 * it to {@code voxels} (the shape in the orientation the icon should show).
 */
public record CutItemUnbakedModel(ItemModel.Unbaked baseModel, boolean[][][] voxels) implements ItemModel.Unbaked {
    @Override
    public MapCodec<CutItemUnbakedModel> type() {
        // Only built in code, never read from or written to JSON.
        return MapCodec.unit(this);
    }

    @Override
    public void resolveDependencies(Resolver resolver) {
        baseModel.resolveDependencies(resolver);
    }

    @Override
    public ItemModel bake(ItemModel.BakingContext context, Matrix4fc transformation) {
        return new CutItemModel(baseModel.bake(context, transformation), voxels);
    }
}
