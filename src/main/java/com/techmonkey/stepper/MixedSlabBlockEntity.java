package com.techmonkey.stepper;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.HolderGetter;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

import net.fabricmc.fabric.api.blockgetter.v2.RenderDataBlockEntity;

/**
 * Remembers the two slabs in a mixed slab, each a normal slab block state (vanilla, modded or
 * Stepper). Normal slabs split the block along Y (bottom, top). Stepper vertical slabs split it
 * along X (west, east) or Z (north, south). "First" is the bottom/west/north half and "second" the
 * top/east/south half. The client gets both for rendering.
 */
public class MixedSlabBlockEntity extends BlockEntity implements RenderDataBlockEntity {
    /** What the client model needs: both halves. */
    public record Halves(BlockState bottom, BlockState top) {
    }

    private @Nullable BlockState bottom;
    private @Nullable BlockState top;
    /** Which way the block is split: Y for normal slabs, X or Z for vertical slabs. */
    private Direction.Axis axis = Direction.Axis.Y;
    /** Set while a player is breaking one half, so only that half drops and the other stays. */
    private @Nullable Boolean breakingTop;

    public MixedSlabBlockEntity(BlockPos pos, BlockState state) {
        super(MixedSlabs.BLOCK_ENTITY_TYPE, pos, state);
    }

    public Direction.Axis axis() {
        return axis;
    }

    /** The first half: bottom, west or north. */
    public @Nullable BlockState bottom() {
        return bottom;
    }

    /** The second half: top, east or south. */
    public @Nullable BlockState top() {
        return top;
    }

    public @Nullable BlockState half(boolean upper) {
        return upper ? top : bottom;
    }

    public void setHalves(BlockState bottomHalf, BlockState topHalf) {
        setHalves(bottomHalf, topHalf, Direction.Axis.Y);
    }

    public void setHalves(BlockState firstHalf, BlockState secondHalf, Direction.Axis splitAxis) {
        this.bottom = firstHalf;
        this.top = secondHalf;
        this.axis = splitAxis;
        setChanged();
        if (level != null) {
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    public @Nullable Boolean breakingTop() {
        return breakingTop;
    }

    public void setBreakingTop(@Nullable Boolean breakingTop) {
        this.breakingTop = breakingTop;
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        bottom = input.read("bottom", BlockState.CODEC).orElse(null);
        top = input.read("top", BlockState.CODEC).orElse(null);
        axis = input.read("axis", Direction.Axis.CODEC).orElse(Direction.Axis.Y);
        if (level != null && level.isClientSide()) {
            // New halves arrived from the server: redraw this block.
            BlockState state = getBlockState();
            level.sendBlockUpdated(worldPosition, state, state, Block.UPDATE_ALL);
        }
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (bottom != null) {
            output.store("bottom", BlockState.CODEC, bottom);
        }
        if (top != null) {
            output.store("top", BlockState.CODEC, top);
        }
        if (axis != Direction.Axis.Y) {
            output.store("axis", Direction.Axis.CODEC, axis);
        }
    }

    @Override
    public CompoundTag getUpdateTag(HolderGetter.Provider registries) {
        return saveCustomOnly(registries);
    }

    @Override
    public @Nullable Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public @Nullable Object getRenderData() {
        return bottom == null || top == null ? null : new Halves(bottom, top);
    }
}
