package com.techmonkey.stepper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.StairBlock;

import com.techmonkey.stepper.mixin.StairBlockAccessor;

/**
 * Full stairs, slabs, vertical slabs and vertical stairs for every block that gets small stairs, from vanilla and
 * every mod. Stairs and slabs only fill the gaps: a block that already has stairs or a slab (stone,
 * oak planks, a mod's own) keeps its own and Stepper doesn't add a second one. Every block gets a
 * vertical slab and vertical stairs unless a mod already made them.
 *
 * <p>Runs once, just before the game locks its block list (see {@code BuiltinRegistryBuilderMixin}),
 * because only then is every mod's stairs and slab registered.
 */
public final class ShapeRegistry {
    /**
     * Shapes for one base block. {@code stairsItem} and {@code slabItem} are the block's own stairs
     * and slab when it has them, or Stepper's; the {@code stepper...} fields are only set when
     * Stepper made that shape.
     */
    public record Entry(Block baseBlock, Identifier baseId, Item baseItem,
            Item stairsItem, @Nullable StepperStairBlock stepperStairs, @Nullable Identifier stepperStairsId,
            Item slabItem, @Nullable StepperSlabBlock stepperSlab, @Nullable Identifier stepperSlabId,
            @Nullable VerticalSlabBlock verticalSlab, @Nullable Item verticalSlabItem, @Nullable Identifier verticalSlabId,
            @Nullable VerticalStairBlock verticalStairs, @Nullable Item verticalStairsItem, @Nullable Identifier verticalStairsId) {
    }

    private static final List<Entry> ENTRIES = new ArrayList<>();
    private static final List<Entry> ENTRIES_VIEW = Collections.unmodifiableList(ENTRIES);
    private static final Map<Block, Entry> BY_BASE = new IdentityHashMap<>();
    private static boolean registered;

    private ShapeRegistry() {
    }

    public static List<Entry> entries() {
        return ENTRIES_VIEW;
    }

    public static @Nullable Entry forBase(Block baseBlock) {
        return BY_BASE.get(baseBlock);
    }

    public static void registerAll() {
        if (registered) {
            return;
        }
        registered = true;

        Map<Block, Item> existingStairs = new IdentityHashMap<>();
        for (Block block : BuiltInRegistries.BLOCK) {
            if (block instanceof StairBlock && !(block instanceof StepperBlock) && block.asItem() != null) {
                Block base = ((StairBlockAccessor) block).stepper$getBase();
                existingStairs.putIfAbsent(base, block.asItem());
            }
        }

        Set<Identifier> baseIds = new HashSet<>();
        for (SmallStairRegistry.Entry small : SmallStairRegistry.entries()) {
            baseIds.add(small.baseId());
        }

        int stairsAdded = 0;
        int slabsAdded = 0;
        int verticalAdded = 0;
        int verticalStairsAdded = 0;
        for (SmallStairRegistry.Entry small : SmallStairRegistry.entries()) {
            Block baseBlock = small.baseBlock();
            Identifier baseId = small.baseId();

            Item stairsItem = existingStairs.get(baseBlock);
            if (stairsItem == null) {
                stairsItem = existingItem(baseId, "_stairs", baseIds);
            }
            StepperStairBlock stepperStairs = null;
            Identifier stairsId = null;
            if (stairsItem == null) {
                stairsId = shapeId("stairs", baseId);
                ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, stairsId);
                stepperStairs = Registry.register(BuiltInRegistries.BLOCK, key,
                        new StepperStairBlock(baseBlock, SmallStairRegistry.copyProperties(baseBlock).setId(key)));
                stairsItem = registerItem(stepperStairs, stairsId);
                stairsAdded++;
            }

            Item slabItem = existingItem(baseId, "_slab", baseIds);
            StepperSlabBlock stepperSlab = null;
            Identifier slabId = null;
            if (slabItem == null) {
                slabId = shapeId("slab", baseId);
                ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, slabId);
                stepperSlab = Registry.register(BuiltInRegistries.BLOCK, key,
                        new StepperSlabBlock(baseBlock, SmallStairRegistry.copyProperties(baseBlock).setId(key)));
                slabItem = registerItem(stepperSlab, slabId);
                slabsAdded++;
            }

            VerticalSlabBlock verticalSlab = null;
            Item verticalSlabItem = null;
            Identifier verticalSlabId = null;
            if (existingItem(baseId, "_vertical_slab", baseIds) == null) {
                verticalSlabId = shapeId("vertical_slab", baseId);
                ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, verticalSlabId);
                verticalSlab = Registry.register(BuiltInRegistries.BLOCK, key,
                        new VerticalSlabBlock(baseBlock, SmallStairRegistry.copyProperties(baseBlock).setId(key)));
                verticalSlabItem = registerItem(verticalSlab, verticalSlabId);
                verticalAdded++;
            }

            VerticalStairBlock verticalStairs = null;
            Item verticalStairsItem = null;
            Identifier verticalStairsId = null;
            if (existingItem(baseId, "_vertical_stairs", baseIds) == null) {
                verticalStairsId = shapeId("vertical_stairs", baseId);
                ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, verticalStairsId);
                verticalStairs = Registry.register(BuiltInRegistries.BLOCK, key,
                        new VerticalStairBlock(baseBlock, SmallStairRegistry.copyProperties(baseBlock).setId(key)));
                verticalStairsItem = registerItem(verticalStairs, verticalStairsId);
                verticalStairsAdded++;
            }

            Entry entry = new Entry(baseBlock, baseId, small.baseItem(),
                    stairsItem, stepperStairs, stairsId,
                    slabItem, stepperSlab, slabId,
                    verticalSlab, verticalSlabItem, verticalSlabId,
                    verticalStairs, verticalStairsItem, verticalStairsId);
            ENTRIES.add(entry);
            BY_BASE.put(baseBlock, entry);
        }
        Stepper.LOGGER.info("Stepper: added {} stairs, {} slabs, {} vertical slabs and {} vertical stairs for {} building blocks",
                stairsAdded, slabsAdded, verticalAdded, verticalStairsAdded, SmallStairRegistry.entries().size());
    }

    /** stepper:{kind}/{mod}/{block}, e.g. stepper:slab/minecraft/end_stone */
    private static Identifier shapeId(String kind, Identifier baseId) {
        return Identifier.fromNamespaceAndPath(Stepper.MOD_ID, kind + "/" + baseId.getNamespace() + "/" + baseId.getPath());
    }

    private static Item registerItem(Block block, Identifier id) {
        ResourceKey<Item> key = ResourceKey.create(Registries.ITEM, id);
        return Registry.register(BuiltInRegistries.ITEM, key, new SmallStairItem(block, new Item.Properties().setId(key).useBlockDescriptionPrefix()));
    }

    /**
     * The block's own stairs or slab, found by name in the same mod: stone_bricks has
     * stone_brick_slab, oak_planks has oak_slab, quartz_block has quartz_slab.
     */
    private static @Nullable Item existingItem(Identifier baseId, String suffix, Set<Identifier> baseIds) {
        for (String stem : nameStems(baseId, baseIds)) {
            Identifier candidate = Identifier.fromNamespaceAndPath(baseId.getNamespace(), stem + suffix);
            if (BuiltInRegistries.ITEM.containsKey(candidate)) {
                return BuiltInRegistries.ITEM.getValue(candidate);
            }
        }
        return null;
    }

    /**
     * The names a block's own shapes may start with. "_block" is only dropped when no other building
     * block has a better claim to the short name: bamboo_stairs belong to bamboo_planks, so
     * bamboo_block doesn't count them as its own.
     */
    static Set<String> nameStems(Identifier baseId, Set<Identifier> baseIds) {
        String path = baseId.getPath();
        Set<String> stems = new LinkedHashSet<>();
        stems.add(path);
        if (path.endsWith("s")) {
            stems.add(path.substring(0, path.length() - 1));
        }
        if (path.endsWith("_planks")) {
            stems.add(path.substring(0, path.length() - "_planks".length()));
        }
        if (path.endsWith("_block")) {
            String stem = path.substring(0, path.length() - "_block".length());
            boolean claimed = false;
            for (String owner : new String[] {stem, stem + "s", stem + "_planks"}) {
                claimed |= baseIds.contains(Identifier.fromNamespaceAndPath(baseId.getNamespace(), owner));
            }
            if (!claimed) {
                stems.add(stem);
            }
        }
        return stems;
    }
}
