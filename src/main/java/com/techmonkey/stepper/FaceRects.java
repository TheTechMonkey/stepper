package com.techmonkey.stepper;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.Direction;

/**
 * The visible faces of a voxel shape from {@link StepperShapes}, merged into as few rectangles as
 * possible. The client models cut the base block's textures to these rectangles.
 *
 * <p>Coordinates are in grid cells. {@code axis} is 0, 1 or 2 for x, y, z; {@code plane} is the
 * grid line the face lies on; a and b are the two axes across the face (a = z for the x axis and
 * x otherwise, b = y for x and z, and z for y), matching how the models read quads.
 */
public final class FaceRects {
    public record Rect(Direction face, int plane, int minA, int maxA, int minB, int maxB) {
        /** True when the face lies on the outside of the block, where a neighbor can hide it. */
        public boolean onBlockBoundary() {
            return plane == 0 || plane == StepperShapes.GRID;
        }
    }

    private static final Map<boolean[][][], Map<Direction, List<Rect>>> CACHE = Collections.synchronizedMap(new IdentityHashMap<>());

    private FaceRects() {
    }

    /** Visible face rectangles of {@code voxels} pointing in {@code face}'s direction. */
    public static List<Rect> of(boolean[][][] voxels, Direction face) {
        return CACHE.computeIfAbsent(voxels, FaceRects::computeAll).get(face);
    }

    public static int axisA(int axis) {
        return axis == 0 ? 2 : 0;
    }

    public static int axisB(int axis) {
        return axis == 1 ? 2 : 1;
    }

    private static Map<Direction, List<Rect>> computeAll(boolean[][][] voxels) {
        Map<Direction, List<Rect>> byFace = new java.util.EnumMap<>(Direction.class);
        for (Direction face : Direction.values()) {
            byFace.put(face, List.copyOf(compute(voxels, face)));
        }
        return byFace;
    }

    private static List<Rect> compute(boolean[][][] voxels, Direction face) {
        int grid = StepperShapes.GRID;
        int axis = face.getAxis().ordinal();
        int axisA = axisA(axis);
        int axisB = axisB(axis);
        boolean positive = face.getAxisDirection() == Direction.AxisDirection.POSITIVE;
        List<Rect> rects = new ArrayList<>();
        int[] cell = new int[3];
        int[] neighbor = new int[3];

        for (int layer = 0; layer < grid; layer++) {
            boolean[][] exposed = new boolean[grid][grid];
            for (int a = 0; a < grid; a++) {
                for (int b = 0; b < grid; b++) {
                    cell[axis] = layer;
                    cell[axisA] = a;
                    cell[axisB] = b;
                    if (!voxels[cell[0]][cell[1]][cell[2]]) {
                        continue;
                    }
                    neighbor[0] = cell[0];
                    neighbor[1] = cell[1];
                    neighbor[2] = cell[2];
                    neighbor[axis] += positive ? 1 : -1;
                    boolean inside = neighbor[axis] >= 0 && neighbor[axis] < grid;
                    exposed[a][b] = !(inside && voxels[neighbor[0]][neighbor[1]][neighbor[2]]);
                }
            }
            int plane = layer + (positive ? 1 : 0);
            // Greedy merge: grow each rectangle along b, then along a while the whole row fits.
            for (int a = 0; a < grid; a++) {
                for (int b = 0; b < grid; b++) {
                    if (!exposed[a][b]) {
                        continue;
                    }
                    int endB = b;
                    while (endB + 1 < grid && exposed[a][endB + 1]) {
                        endB++;
                    }
                    int endA = a;
                    growA:
                    while (endA + 1 < grid) {
                        for (int bb = b; bb <= endB; bb++) {
                            if (!exposed[endA + 1][bb]) {
                                break growA;
                            }
                        }
                        endA++;
                    }
                    for (int aa = a; aa <= endA; aa++) {
                        for (int bb = b; bb <= endB; bb++) {
                            exposed[aa][bb] = false;
                        }
                    }
                    rects.add(new Rect(face, plane, a, endA + 1, b, endB + 1));
                }
            }
        }
        return rects;
    }
}
