package com.techmonkey.stepper.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import it.unimi.dsi.fastutil.ints.IntList;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.item.ClientItem;
import net.minecraft.client.resources.model.ClientItemInfoLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientLifecycleEvents;
import net.fabricmc.fabric.api.event.client.player.ClientPlayerBlockBreakEvents;
import net.fabricmc.fabric.api.client.model.loading.v1.ModelLoadingPlugin;
import net.fabricmc.fabric.api.client.rendering.v1.BlockColorRegistry;
import net.fabricmc.fabric.api.client.rendering.v1.BlockTintsFactory;

import com.techmonkey.stepper.MixedSlabBlock;
import com.techmonkey.stepper.MixedSlabs;
import com.techmonkey.stepper.ShapeRegistry;
import com.techmonkey.stepper.SmallStairRegistry;
import com.techmonkey.stepper.StepperShapes;
import com.techmonkey.stepper.StepperBlock;

public class StepperClient implements ClientModInitializer {
    @Override
    public void onInitializeClient() {
        List<SmallStairRegistry.Entry> entries = SmallStairRegistry.entries();

        // Block models: built in code from each base block's model (see CutBlockModel).
        ModelLoadingPlugin.register(pluginContext -> {
            for (SmallStairRegistry.Entry entry : entries) {
                CutBlockUnbakedModel model = new CutBlockUnbakedModel(entry.baseBlock());
                for (Block block : stepperBlocks(entry)) {
                    pluginContext.registerBlockStateResolver(block, resolverContext -> {
                        for (BlockState state : resolverContext.block().getStateDefinition().getPossibleStates()) {
                            resolverContext.setModel(state, model);
                        }
                    });
                }
            }
            MixedSlabModel.Unbaked mixedModel = new MixedSlabModel.Unbaked();
            for (Block block : List.of(MixedSlabs.SOLID, MixedSlabs.SEE_THROUGH)) {
                pluginContext.registerBlockStateResolver(block, resolverContext -> {
                    for (BlockState state : resolverContext.block().getStateDefinition().getPossibleStates()) {
                        resolverContext.setModel(state, mixedModel);
                    }
                });
            }
        });

        // Breaking one half of a mixed slab: show the other half right away, before the server says so.
        ClientPlayerBlockBreakEvents.AFTER.register((level, player, pos, state) -> {
            if (state.getBlock() instanceof MixedSlabBlock) {
                MixedSlabs.leaveOtherHalf(level, pos, state, MixedSlabs.lastBrokenOnClient);
            }
        });

        // Tinting: a small grass block stair (or any tinted modded block) gets the same colors
        // as its base block at the same position. Registered once the client has started, so
        // small stairs for blocks from mods that load after Stepper are included too.
        ClientLifecycleEvents.CLIENT_STARTED.register(client -> {
            Block[] blocks = entries.stream()
                    .flatMap(entry -> stepperBlocks(entry).stream())
                    .toArray(Block[]::new);
            if (blocks.length > 0) {
                BlockColorRegistry.register(StepperClient::collectBaseTints, blocks);
            }
        });
    }

    /** Every block Stepper made for this entry's base block. */
    private static List<Block> stepperBlocks(SmallStairRegistry.Entry entry) {
        List<Block> blocks = new ArrayList<>(List.of(entry.block(), entry.verticalBlock()));
        ShapeRegistry.Entry shapes = ShapeRegistry.forBase(entry.baseBlock());
        if (shapes != null) {
            if (shapes.stepperStairs() != null) {
                blocks.add(shapes.stepperStairs());
            }
            if (shapes.stepperSlab() != null) {
                blocks.add(shapes.stepperSlab());
            }
            if (shapes.verticalSlab() != null) {
                blocks.add(shapes.verticalSlab());
            }
            if (shapes.verticalStairs() != null) {
                blocks.add(shapes.verticalStairs());
            }
        }
        return blocks;
    }

    private static void collectBaseTints(BlockState state, BlockAndTintGetter level, BlockPos pos, IntList tintValues) {
        if (!(state.getBlock() instanceof StepperBlock stepperBlock)) {
            return;
        }
        BlockState baseState = stepperBlock.getBaseBlock().defaultBlockState();
        List<BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(baseState);
        if (!sources.isEmpty()) {
            for (BlockTintSource source : sources) {
                tintValues.add(source == null ? -1 : source.colorInWorld(baseState, level, pos));
            }
            return;
        }
        BlockTintsFactory baseFactory = BlockColorRegistry.getFactory(baseState);
        if (baseFactory != null) {
            baseFactory.collect(baseState, level, pos, tintValues);
        }
    }

    /**
     * Called from {@code ClientItemInfoLoaderMixin} after item definitions are loaded. Stepper's
     * items don't have item definition files, so each one gets its base block's item definition
     * wrapped in {@link CutItemUnbakedModel}, which cuts the base item's faces down to the shape.
     */
    public static ClientItemInfoLoader.LoadedClientInfos addSmallStairItems(ClientItemInfoLoader.LoadedClientInfos loaded) {
        Map<Identifier, ClientItem> contents = new HashMap<>(loaded.contents());
        int added = 0;
        for (SmallStairRegistry.Entry entry : SmallStairRegistry.entries()) {
            Identifier baseItemId = BuiltInRegistries.ITEM.getKey(entry.baseItem());
            ClientItem baseItem = contents.get(baseItemId);
            if (baseItem == null) {
                continue;
            }
            // Icons use the base block's inventory angle (north and east sides showing), not the
            // stair item angle, so stairs face south to show their steps like vanilla stair icons.
            // Slabs sit on the bottom; vertical shapes go against the far (south) side.
            Map<Identifier, boolean[][][]> icons = new LinkedHashMap<>();
            icons.put(entry.id(), StepperShapes.smallStair(Direction.SOUTH, Half.BOTTOM, StairsShape.STRAIGHT));
            icons.put(entry.verticalId(), StepperShapes.verticalSmallStair(Direction.SOUTH));
            ShapeRegistry.Entry shapes = ShapeRegistry.forBase(entry.baseBlock());
            if (shapes != null) {
                if (shapes.stepperStairsId() != null) {
                    icons.put(shapes.stepperStairsId(), StepperShapes.stair(Direction.SOUTH, Half.BOTTOM, StairsShape.STRAIGHT));
                }
                if (shapes.stepperSlabId() != null) {
                    icons.put(shapes.stepperSlabId(), StepperShapes.slab(SlabType.BOTTOM));
                }
                if (shapes.verticalSlabId() != null) {
                    icons.put(shapes.verticalSlabId(), StepperShapes.verticalSlab(Direction.SOUTH));
                }
                if (shapes.verticalStairsId() != null) {
                    icons.put(shapes.verticalStairsId(), StepperShapes.verticalStair(Direction.SOUTH));
                }
            }
            for (Map.Entry<Identifier, boolean[][][]> icon : icons.entrySet()) {
                if (contents.containsKey(icon.getKey())) {
                    continue; // A resource pack provides a real definition; use it.
                }
                contents.put(icon.getKey(), new ClientItem(new CutItemUnbakedModel(baseItem.model(), icon.getValue()), baseItem.properties(), baseItem.registrySwapper()));
                added++;
            }
        }
        return added == 0 ? loaded : new ClientItemInfoLoader.LoadedClientInfos(contents);
    }
}
