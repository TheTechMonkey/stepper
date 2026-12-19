package com.techmonkey.stepper;

import java.util.Set;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Registry;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.material.PushReaction;

import net.fabricmc.fabric.api.event.player.PlayerBlockBreakEvents;
import net.fabricmc.fabric.api.event.player.PlayerPickItemEvents;

/**
 * Slab mixing: putting any slab into the empty half of any other slab's space makes a
 * {@link MixedSlabBlock} instead of vanilla's double slab, even for two slabs of the same kind.
 * {@code SlabBlockMixin} hooks vanilla slab placement into this class, and
 * {@link VerticalSlabBlock} does the same for two vertical slabs side by side.
 */
public final class MixedSlabs {
    public static MixedSlabBlock SOLID;
    public static MixedSlabBlock SEE_THROUGH;
    public static BlockEntityType<MixedSlabBlockEntity> BLOCK_ENTITY_TYPE;

    /** Two halves waiting for the mixed slab block that is being placed at {@code pos}. */
    public record PendingMix(Level level, BlockPos pos, BlockState bottom, BlockState top, BlockState placedHalf, Direction.Axis axis) {
    }

    private static final ThreadLocal<PendingMix> PENDING = new ThreadLocal<>();

    /** The mixed slab the local player just broke (client only), so its other half can be put back at once. */
    public static @Nullable MixedSlabBlockEntity lastBrokenOnClient;

    private MixedSlabs() {
    }

    static void init() {
        SOLID = register("mixed_slab", BlockBehaviour.Properties.of()
                .strength(2.0F, 6.0F)
                .pushReaction(PushReaction.IMMOVEABLE));
        SEE_THROUGH = register("mixed_slab_see_through", BlockBehaviour.Properties.of()
                .strength(2.0F, 6.0F)
                .pushReaction(PushReaction.IMMOVEABLE)
                .noOcclusion()
                .isViewBlocking((state, level, pos, box) -> false)
                .isSuffocating((state, level, pos) -> false)
                .isRedstoneConductor((state, level, pos) -> false));
        Identifier entityId = Identifier.fromNamespaceAndPath(Stepper.MOD_ID, "mixed_slab");
        BLOCK_ENTITY_TYPE = Registry.register(BuiltInRegistries.BLOCK_ENTITY_TYPE, entityId,
                new BlockEntityType<>(MixedSlabBlockEntity::new, Set.of(SOLID, SEE_THROUGH)));

        // Breaking one half: put the other half back as a normal slab.
        PlayerBlockBreakEvents.AFTER.register((level, player, pos, state, blockEntity) -> leaveOtherHalf(level, pos, state, blockEntity));

        // Middle-click picks the half you're looking at.
        PlayerPickItemEvents.BLOCK.register((player, pos, state, includeData) -> {
            if (state.getBlock() instanceof MixedSlabBlock && player.level().getBlockEntity(pos) instanceof MixedSlabBlockEntity mixed) {
                BlockState half = mixed.half(MixedSlabBlock.isLookingAtSecond(player, pos, mixed.axis()));
                return half == null ? null : new ItemStack(half.getBlock());
            }
            return null;
        });
    }

    private static MixedSlabBlock register(String path, BlockBehaviour.Properties properties) {
        ResourceKey<Block> key = ResourceKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(Stepper.MOD_ID, path));
        return Registry.register(BuiltInRegistries.BLOCK, key, new MixedSlabBlock(properties.setId(key)));
    }

    /** Called on both sides after a mixed slab was broken by a player. */
    public static void leaveOtherHalf(Level level, BlockPos pos, BlockState brokenState, @Nullable Object blockEntity) {
        if (!(brokenState.getBlock() instanceof MixedSlabBlock) || !(blockEntity instanceof MixedSlabBlockEntity mixed)) {
            return;
        }
        Boolean brokeTop = mixed.breakingTop();
        if (brokeTop == null) {
            return;
        }
        BlockState remaining = mixed.half(!brokeTop);
        if (remaining != null && level.getBlockState(pos).isAir()) {
            level.setBlock(pos, remaining, Block.UPDATE_ALL);
        }
    }

    /** True if {@code state} is a single slab, top or bottom, from any mod. */
    public static boolean isSingleSlab(BlockState state) {
        return state.getBlock() instanceof SlabBlock && state.hasProperty(SlabBlock.TYPE) && state.getValue(SlabBlock.TYPE) != SlabType.DOUBLE;
    }

    /** The single-slab state of {@code slabBlock} in the given half, dry. */
    public static BlockState half(Block slabBlock, boolean top) {
        BlockState state = slabBlock.defaultBlockState().setValue(SlabBlock.TYPE, top ? SlabType.TOP : SlabType.BOTTOM);
        return state.hasProperty(SlabBlock.WATERLOGGED) ? state.setValue(SlabBlock.WATERLOGGED, false) : state;
    }

    /**
     * Placing {@code placingSlab} into the empty half next to {@code existing}: remember both
     * halves and return the mixed slab block state to place.
     */
    public static BlockState startMix(Level level, BlockPos pos, BlockState existing, Block placingSlab) {
        boolean existingIsTop = existing.getValue(SlabBlock.TYPE) == SlabType.TOP;
        BlockState existingHalf = half(existing.getBlock(), existingIsTop);
        BlockState placedHalf = half(placingSlab, !existingIsTop);
        BlockState bottom = existingIsTop ? placedHalf : existingHalf;
        BlockState top = existingIsTop ? existingHalf : placedHalf;
        PENDING.set(new PendingMix(level, pos.immutable(), bottom, top, placedHalf, Direction.Axis.Y));
        boolean solid = bottom.canOcclude() && top.canOcclude();
        return (solid ? SOLID : SEE_THROUGH).defaultBlockState();
    }

    /** True if {@code state} is a Stepper vertical slab. */
    public static boolean isVerticalSlab(BlockState state) {
        return state.getBlock() instanceof VerticalSlabBlock;
    }

    /** The vertical slab state of {@code verticalSlab} against the {@code facing} side, dry. */
    public static BlockState verticalHalf(Block verticalSlab, Direction facing) {
        return verticalSlab.defaultBlockState().setValue(VerticalSlabBlock.FACING, facing).setValue(VerticalSlabBlock.WATERLOGGED, false);
    }

    /**
     * Placing vertical slab {@code placingSlab} into the empty half beside vertical slab
     * {@code existing}: remember both halves and return the mixed slab block state to place.
     */
    public static BlockState startVerticalMix(Level level, BlockPos pos, BlockState existing, Block placingSlab) {
        Direction existingSide = existing.getValue(VerticalSlabBlock.FACING);
        BlockState existingHalf = verticalHalf(existing.getBlock(), existingSide);
        BlockState placedHalf = verticalHalf(placingSlab, existingSide.getOpposite());
        boolean existingIsSecond = existingSide.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        BlockState first = existingIsSecond ? placedHalf : existingHalf;
        BlockState second = existingIsSecond ? existingHalf : placedHalf;
        PENDING.set(new PendingMix(level, pos.immutable(), first, second, placedHalf, existingSide.getAxis()));
        boolean solid = first.canOcclude() && second.canOcclude();
        return (solid ? SOLID : SEE_THROUGH).defaultBlockState();
    }

    static @Nullable PendingMix takePending(Level level, BlockPos pos) {
        PendingMix pending = PENDING.get();
        PENDING.remove();
        if (pending == null || pending.level() != level || !pending.pos().equals(pos)) {
            return null;
        }
        return pending;
    }
}
