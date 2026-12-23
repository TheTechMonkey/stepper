package com.techmonkey.stepper;

import java.util.EnumMap;
import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Geometry of every Stepper shape, shared by the collision shape (server and client) and the
 * client models, so what you see always matches what you walk on.
 *
 * <p>Shapes live on a 6x6x6 grid, which fits both thirds (small stairs) and halves (stairs and
 * slabs). Voxel arrays are indexed [x][y][z] and shared: do not modify them.
 */
public final class StepperShapes {
    /** Grid size on every axis. */
    public static final int GRID = 6;
    private static final int HALF = GRID / 2;

    private static final Map<Direction, Map<Half, Map<StairsShape, boolean[][][]>>> SMALL_STAIRS = new EnumMap<>(Direction.class);
    private static final Map<Direction, Map<Half, Map<StairsShape, boolean[][][]>>> STAIRS = new EnumMap<>(Direction.class);
    private static final Map<Direction, boolean[][][]> VERTICAL_SMALL_STAIRS = new EnumMap<>(Direction.class);
    private static final Map<Direction, boolean[][][]> VERTICAL_STAIRS = new EnumMap<>(Direction.class);
    private static final Map<Direction, boolean[][][]> VERTICAL_SLABS = new EnumMap<>(Direction.class);
    private static final Map<SlabType, boolean[][][]> SLABS = new EnumMap<>(SlabType.class);
    private static final Map<boolean[][][], VoxelShape> SHAPES = new IdentityHashMap<>();

    static {
        for (Direction facing : Direction.Plane.HORIZONTAL) {
            Map<Half, Map<StairsShape, boolean[][][]>> smallByHalf = new EnumMap<>(Half.class);
            Map<Half, Map<StairsShape, boolean[][][]>> stairsByHalf = new EnumMap<>(Half.class);
            for (Half half : Half.values()) {
                Map<StairsShape, boolean[][][]> smallByShape = new EnumMap<>(StairsShape.class);
                Map<StairsShape, boolean[][][]> stairsByShape = new EnumMap<>(StairsShape.class);
                for (StairsShape stairsShape : StairsShape.values()) {
                    smallByShape.put(stairsShape, remember(buildStepped(facing, half, stairsShape, 3, 2)));
                    stairsByShape.put(stairsShape, remember(buildStepped(facing, half, stairsShape, 2, 2)));
                }
                smallByHalf.put(half, smallByShape);
                stairsByHalf.put(half, stairsByShape);
            }
            SMALL_STAIRS.put(facing, smallByHalf);
            STAIRS.put(facing, stairsByHalf);
            VERTICAL_SMALL_STAIRS.put(facing, remember(buildVerticalStair(facing, 3)));
            VERTICAL_STAIRS.put(facing, remember(buildVerticalStair(facing, 2)));
            VERTICAL_SLABS.put(facing, remember(buildVerticalSlab(facing)));
        }
        SLABS.put(SlabType.BOTTOM, remember(fill(0, 0, 0, GRID, HALF, GRID)));
        SLABS.put(SlabType.TOP, remember(fill(0, HALF, 0, GRID, GRID, GRID)));
        SLABS.put(SlabType.DOUBLE, remember(fill(0, 0, 0, GRID, GRID, GRID)));
    }

    private StepperShapes() {
    }

    public static boolean[][][] smallStair(Direction facing, Half half, StairsShape stairsShape) {
        return SMALL_STAIRS.get(facing).get(half).get(stairsShape);
    }

    public static boolean[][][] stair(Direction facing, Half half, StairsShape stairsShape) {
        return STAIRS.get(facing).get(half).get(stairsShape);
    }

    public static boolean[][][] verticalSmallStair(Direction facing) {
        return VERTICAL_SMALL_STAIRS.get(facing);
    }

    public static boolean[][][] verticalStair(Direction facing) {
        return VERTICAL_STAIRS.get(facing);
    }

    public static boolean[][][] slab(SlabType type) {
        return SLABS.get(type);
    }

    public static boolean[][][] verticalSlab(Direction facing) {
        return VERTICAL_SLABS.get(facing);
    }

    /** The collision and outline shape for a voxel array from this class. */
    public static VoxelShape shape(boolean[][][] voxels) {
        return SHAPES.get(voxels);
    }

    /** Occupied cells for any Stepper block state. */
    public static boolean[][][] voxels(BlockState state) {
        // Before VerticalSmallStairBlock, which it extends.
        if (state.getBlock() instanceof VerticalStairBlock) {
            return verticalStair(state.getValue(VerticalStairBlock.FACING));
        }
        if (state.getBlock() instanceof VerticalSmallStairBlock) {
            return verticalSmallStair(state.getValue(VerticalSmallStairBlock.FACING));
        }
        if (state.getBlock() instanceof VerticalSlabBlock) {
            return verticalSlab(state.getValue(VerticalSlabBlock.FACING));
        }
        if (state.getBlock() instanceof StepperSlabBlock) {
            return slab(state.getValue(SlabBlock.TYPE));
        }
        if (state.getBlock() instanceof StepperStairBlock) {
            return stair(state.getValue(StairBlock.FACING), state.getValue(StairBlock.HALF), state.getValue(StairBlock.SHAPE));
        }
        return smallStair(state.getValue(StairBlock.FACING), state.getValue(StairBlock.HALF), state.getValue(StairBlock.SHAPE));
    }

    private static boolean[][][] remember(boolean[][][] voxels) {
        SHAPES.put(voxels, buildShape(voxels));
        return voxels;
    }

    /**
     * Stair-like shapes, worked out on a coarse grid of {@code steps} cells per side and scaled
     * up. A column's height (in coarse cells) is {@code tallest - depth}, where depth is the
     * distance from the back. Outer corners keep only the deeper of the two depths, inner corners
     * the shallower, the same rules vanilla stairs use. The top half is the bottom half flipped.
     *
     * <ul>
     *   <li>Small stairs: 3 coarse cells (thirds), back row 2 tall, so two 1/3 steps.</li>
     *   <li>Full stairs: 2 coarse cells (halves), back row 2 tall, front row 1 tall: vanilla stairs.</li>
     * </ul>
     */
    private static boolean[][][] buildStepped(Direction facing, Half half, StairsShape stairsShape, int steps, int tallest) {
        int scale = GRID / steps;
        boolean[][][] voxels = new boolean[GRID][GRID][GRID];
        for (int x = 0; x < GRID; x++) {
            for (int z = 0; z < GRID; z++) {
                int coarseX = x / scale;
                int coarseZ = z / scale;
                int depth = depthFromSide(facing, coarseX, coarseZ, steps);
                int depthOfSide = switch (stairsShape) {
                    case OUTER_RIGHT, INNER_RIGHT -> depthFromSide(facing.getClockWise(), coarseX, coarseZ, steps);
                    case OUTER_LEFT, INNER_LEFT -> depthFromSide(facing.getCounterClockWise(), coarseX, coarseZ, steps);
                    case STRAIGHT -> depth;
                };
                int effectiveDepth = switch (stairsShape) {
                    case OUTER_RIGHT, OUTER_LEFT -> Math.max(depth, depthOfSide);
                    case INNER_RIGHT, INNER_LEFT -> Math.min(depth, depthOfSide);
                    case STRAIGHT -> depth;
                };
                int height = Math.max(0, tallest - effectiveDepth) * scale;
                // Full stairs always keep their bottom slab, even in front.
                if (steps == 2) {
                    height = Math.max(height, HALF);
                }
                for (int step = 0; step < height; step++) {
                    int y = half == Half.BOTTOM ? step : GRID - 1 - step;
                    voxels[x][y][z] = true;
                }
            }
        }
        return voxels;
    }

    /**
     * A stair's side profile stood up full height in the corner between FACING and FACING
     * clockwise: a coarse cell is filled when its distances from the two walls add up to 1 or
     * less. With 3 steps (thirds) that's the small stair, with 2 (halves) the full stair.
     */
    private static boolean[][][] buildVerticalStair(Direction facing, int steps) {
        int scale = GRID / steps;
        boolean[][][] voxels = new boolean[GRID][GRID][GRID];
        for (int x = 0; x < GRID; x++) {
            for (int z = 0; z < GRID; z++) {
                int coarseX = x / scale;
                int coarseZ = z / scale;
                if (depthFromSide(facing, coarseX, coarseZ, steps) + depthFromSide(facing.getClockWise(), coarseX, coarseZ, steps) <= 1) {
                    for (int y = 0; y < GRID; y++) {
                        voxels[x][y][z] = true;
                    }
                }
            }
        }
        return voxels;
    }

    /** Half a block, full height, against the FACING side. */
    private static boolean[][][] buildVerticalSlab(Direction facing) {
        return switch (facing) {
            case NORTH -> fill(0, 0, 0, GRID, GRID, HALF);
            case SOUTH -> fill(0, 0, HALF, GRID, GRID, GRID);
            case WEST -> fill(0, 0, 0, HALF, GRID, GRID);
            case EAST -> fill(HALF, 0, 0, GRID, GRID, GRID);
            default -> throw new IllegalArgumentException("Not a horizontal direction: " + facing);
        };
    }

    private static boolean[][][] fill(int minX, int minY, int minZ, int maxX, int maxY, int maxZ) {
        boolean[][][] voxels = new boolean[GRID][GRID][GRID];
        for (int x = minX; x < maxX; x++) {
            for (int y = minY; y < maxY; y++) {
                for (int z = minZ; z < maxZ; z++) {
                    voxels[x][y][z] = true;
                }
            }
        }
        return voxels;
    }

    /** Distance in coarse cells from the given side of the block (0 = touching that side). */
    private static int depthFromSide(Direction side, int coarseX, int coarseZ, int steps) {
        return switch (side) {
            case NORTH -> coarseZ;
            case SOUTH -> steps - 1 - coarseZ;
            case WEST -> coarseX;
            case EAST -> steps - 1 - coarseX;
            default -> throw new IllegalArgumentException("Not a horizontal direction: " + side);
        };
    }

    private static VoxelShape buildShape(boolean[][][] voxels) {
        VoxelShape shape = Shapes.empty();
        double cell = 1.0 / GRID;
        for (int x = 0; x < GRID; x++) {
            for (int y = 0; y < GRID; y++) {
                for (int z = 0; z < GRID; z++) {
                    if (voxels[x][y][z]) {
                        shape = Shapes.or(shape, Shapes.box(x * cell, y * cell, z * cell, (x + 1) * cell, (y + 1) * cell, (z + 1) * cell));
                    }
                }
            }
        }
        return shape.optimize();
    }
}
