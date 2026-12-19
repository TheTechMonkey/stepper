package com.techmonkey.stepper;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.sounds.BlockSoundSet;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;

/**
 * Two slabs sharing one block space: any bottom slab with any top slab, or two Stepper vertical
 * slabs side by side, including two of the same kind. It looks and acts like a full block, but each half mines, drops and picks on its own: mine
 * the half you're looking at and the other half stays as a normal slab.
 *
 * <p>There are two of these blocks: one for when both halves are solid, and a see-through one for
 * when either half is glass-like, so neighbors and light behave correctly.
 */
public class MixedSlabBlock extends Block implements EntityBlock {
    /** Sound of the slab being placed right now, so placing a mixed slab sounds like that slab. */
    static final ThreadLocal<BlockState> PLACING_HALF = new ThreadLocal<>();

    public MixedSlabBlock(Properties properties) {
        super(properties);
    }

    @Override
    public BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
        return new MixedSlabBlockEntity(pos, state);
    }

    @Override
    public void setPlacedBy(Level level, BlockPos pos, BlockState state, @Nullable LivingEntity placer, ItemStack stack) {
        super.setPlacedBy(level, pos, state, placer, stack);
        MixedSlabs.PendingMix pending = MixedSlabs.takePending(level, pos);
        if (pending != null && level.getBlockEntity(pos) instanceof MixedSlabBlockEntity mixed) {
            mixed.setHalves(pending.bottom(), pending.top(), pending.axis());
            PLACING_HALF.set(pending.placedHalf());
        }
    }

    @Override
    protected Optional<ResourceKey<BlockSoundSet>> getSounds(BlockState state) {
        BlockState placing = PLACING_HALF.get();
        if (placing != null) {
            PLACING_HALF.remove();
            return placing.getSounds();
        }
        return super.getSounds(state);
    }

    /** Which half the player is looking at in a block split along Y, or the bottom half if that can't be told. */
    public static boolean isLookingAtTop(Player player, BlockPos pos) {
        return isLookingAtSecond(player, pos, Direction.Axis.Y);
    }

    /**
     * True if the player is looking at the second half (top, east or south) of a block split along
     * {@code axis}; the first half if that can't be told.
     */
    public static boolean isLookingAtSecond(Player player, BlockPos pos, Direction.Axis axis) {
        HitResult hit = player.pick(player.blockInteractionRange(), 1.0F, false);
        if (hit instanceof BlockHitResult blockHit && blockHit.getType() == HitResult.Type.BLOCK && blockHit.getBlockPos().equals(pos)) {
            Direction face = blockHit.getDirection();
            if (face.getAxis() == axis) {
                return face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            }
            double along = axis.choose(blockHit.getLocation().x - pos.getX(), blockHit.getLocation().y - pos.getY(),
                    blockHit.getLocation().z - pos.getZ());
            return along >= 0.5;
        }
        return false;
    }

    private static boolean lookingAtSecond(Player player, BlockPos pos, MixedSlabBlockEntity mixed) {
        return isLookingAtSecond(player, pos, mixed.axis());
    }

    @Override
    protected float getDestroyProgress(BlockState state, Player player, BlockGetter level, BlockPos pos) {
        if (level.getBlockEntity(pos) instanceof MixedSlabBlockEntity mixed) {
            BlockState half = mixed.half(lookingAtSecond(player, pos, mixed));
            if (half != null) {
                return half.getDestroyProgress(player, level, pos);
            }
        }
        return super.getDestroyProgress(state, player, level, pos);
    }

    @Override
    public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
        if (level.getBlockEntity(pos) instanceof MixedSlabBlockEntity mixed) {
            mixed.setBreakingTop(lookingAtSecond(player, pos, mixed));
            if (level.isClientSide()) {
                MixedSlabs.lastBrokenOnClient = mixed;
            }
        }
        return super.playerWillDestroy(level, pos, state, player);
    }

    /**
     * A player breaking one half: only that half drops, and only with a tool that could harvest it.
     * Anything else (explosions, commands): both halves drop.
     */
    @Override
    protected List<ItemStack> getDrops(BlockState state, LootParams.Builder params) {
        if (!(params.getOptionalParameter(LootContextParams.BLOCK_ENTITY) instanceof MixedSlabBlockEntity mixed)) {
            return List.of();
        }
        Boolean breakingTop = mixed.breakingTop();
        List<ItemStack> drops = new ArrayList<>();
        for (boolean upper : new boolean[] {false, true}) {
            if (breakingTop != null && breakingTop != upper) {
                continue;
            }
            BlockState half = mixed.half(upper);
            if (half == null) {
                continue;
            }
            if (breakingTop != null && half.requiresCorrectToolForDrops()
                    && params.getOptionalParameter(LootContextParams.THIS_ENTITY) instanceof Player player
                    && !player.hasCorrectToolForDrops(half)) {
                continue;
            }
            drops.addAll(half.getDrops(params));
        }
        return drops;
    }

    @Override
    protected ItemStack getCloneItemStack(LevelReader level, BlockPos pos, BlockState state, boolean includeData) {
        if (level.getBlockEntity(pos) instanceof MixedSlabBlockEntity mixed && mixed.bottom() != null) {
            return new ItemStack(mixed.bottom().getBlock());
        }
        return ItemStack.EMPTY;
    }
}
