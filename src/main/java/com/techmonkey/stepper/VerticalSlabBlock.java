package com.techmonkey.stepper;

import java.util.List;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Half a block standing upright against one side ({@link #FACING}). Placed with a plain
 * right-click: it goes against the side of the space nearest to where you click, so clicking the
 * side of a block puts it flat against that block.
 *
 * <p>Another vertical slab can go into the empty half beside it (any kind, including the same
 * kind): the two become a {@link MixedSlabBlock}, like stacking two normal slabs.
 */
public class VerticalSlabBlock extends Block implements StepperBlock, SimpleWaterloggedBlock {
    public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
    public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;

    private final Block baseBlock;

    public VerticalSlabBlock(Block baseBlock, Properties properties) {
        super(properties);
        this.baseBlock = baseBlock;
        registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(WATERLOGGED, false));
    }

    @Override
    public Block getBaseBlock() {
        return baseBlock;
    }

    @Override
    protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
        builder.add(FACING, WATERLOGGED);
    }

    /** Lets another vertical slab fill the empty half, like vanilla lets a slab fill a slab. */
    @Override
    protected boolean canBeReplaced(BlockState state, BlockPlaceContext context) {
        if (!(context.getItemInHand().getItem() instanceof BlockItem blockItem) || !(blockItem.getBlock() instanceof VerticalSlabBlock)) {
            return super.canBeReplaced(state, context);
        }
        if (!context.replacingClickedOnBlock()) {
            return true;
        }
        Direction side = state.getValue(FACING);
        if (context.getClickedFace() == side.getOpposite()) {
            return true; // Clicked the slab's open face, which sits in the middle of the block.
        }
        BlockPos pos = context.getClickedPos();
        double along = side.getAxis().choose(context.getClickLocation().x - pos.getX(), 0.0, context.getClickLocation().z - pos.getZ());
        boolean slabOnPositiveSide = side.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        return slabOnPositiveSide ? along < 0.5 : along > 0.5;
    }

    @Override
    public @Nullable BlockState getStateForPlacement(BlockPlaceContext context) {
        BlockPos pos = context.getClickedPos();
        BlockState existing = context.getLevel().getBlockState(pos);
        if (MixedSlabs.isVerticalSlab(existing)) {
            return MixedSlabs.startVerticalMix(context.getLevel(), pos, existing, this);
        }
        Vec3 hit = context.getClickLocation();
        double offsetX = hit.x - pos.getX() - 0.5;
        double offsetZ = hit.z - pos.getZ() - 0.5;
        Direction facing;
        if (Math.abs(offsetX) < 1.0E-4 && Math.abs(offsetZ) < 1.0E-4) {
            facing = context.getHorizontalDirection();
        } else if (Math.abs(offsetX) > Math.abs(offsetZ)) {
            facing = offsetX > 0 ? Direction.EAST : Direction.WEST;
        } else {
            facing = offsetZ > 0 ? Direction.SOUTH : Direction.NORTH;
        }
        boolean water = context.getLevel().getFluidState(pos).getType() == Fluids.WATER;
        return defaultBlockState().setValue(FACING, facing).setValue(WATERLOGGED, water);
    }

    @Override
    protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
        return StepperShapes.shape(StepperShapes.verticalSlab(state.getValue(FACING)));
    }

    @Override
    protected boolean useShapeForLightOcclusion(BlockState state) {
        return true;
    }

    @Override
    protected BlockState rotate(BlockState state, Rotation rotation) {
        return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
    }

    @Override
    protected BlockState mirror(BlockState state, Mirror mirror) {
        return state.setValue(FACING, mirror.mirror(state.getValue(FACING)));
    }

    @Override
    protected FluidState getFluidState(BlockState state) {
        return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource() : super.getFluidState(state);
    }

    @Override
    protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess scheduledTickAccess, BlockPos pos,
            Direction direction, BlockPos neighborPos, BlockState neighborState, RandomSource random) {
        if (state.getValue(WATERLOGGED)) {
            scheduledTickAccess.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
        }
        return super.updateShape(state, level, scheduledTickAccess, pos, direction, neighborPos, neighborState, random);
    }

    @Override
    public MutableComponent getName() {
        return Component.translatable("block.stepper.vertical_slab", baseBlock.getName());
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
