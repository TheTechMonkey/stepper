package com.techmonkey.stepper.selftest;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BooleanSupplier;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.block.state.properties.StairsShape;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.shapes.BooleanOp;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;

import net.fabricmc.api.ModInitializer;
import net.fabricmc.fabric.api.entity.FakePlayer;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerLifecycleEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;

import com.techmonkey.stepper.MixedSlabBlockEntity;
import com.techmonkey.stepper.MixedSlabs;
import com.techmonkey.stepper.ShapeRegistry;
import com.techmonkey.stepper.SmallStairRegistry;
import com.techmonkey.stepper.Stepper;
import com.techmonkey.stepper.StepperShapes;
import com.techmonkey.stepper.VerticalSlabBlock;
import com.techmonkey.stepper.VerticalStairBlock;

/**
 * Dev-only checks, not part of the released mod. With -Dstepper.selftest=server the dev server runs
 * the checks and stops. With =client the checks run in the singleplayer world and a showcase of the
 * new shapes is built where the client self-test takes its screenshot.
 */
public final class StepperSelfTest implements ModInitializer {
    public static final String MODE = System.getProperty("stepper.selftest", "");
    /** Where the showcase is built, in the sky above spawn so nothing is in the way. */
    public static final BlockPos SHOWCASE = new BlockPos(0, 200, 0);

    private final List<String> failures = new ArrayList<>();
    private int serverTicks;
    private boolean breakChecksDone;
    private BlockPos mixPos;
    private BlockPos samePos;
    private BlockPos verticalMixPos;
    private BlockPos verticalSamePos;
    private BlockPos verticalStairPos;

    @Override
    public void onInitialize() {
        ServerLifecycleEvents.SERVER_STARTED.register(server -> {
            try {
                runChecks(server);
            } catch (Throwable unexpected) {
                failures.add("unexpected exception: " + unexpected);
                Stepper.LOGGER.error("SELFTEST exception", unexpected);
            }
        });
        // Breaking needs the test area to be a fully loaded (entity-ticking) chunk so the drops
        // appear as item entities; give the forced chunk a few seconds first, longer in a big pack.
        ServerTickEvents.END_SERVER_TICK.register(server -> {
            boolean ready = ++serverTicks >= 80 && mixPos != null && server.overworld().isPositionEntityTicking(mixPos);
            if (breakChecksDone || !ready && serverTicks < 1200) {
                return;
            }
            breakChecksDone = true;
            Stepper.LOGGER.info("SELFTEST diag break checks at tick {}, area ready: {}", serverTicks, ready);
            try {
                runBreakChecks(server);
            } catch (Throwable unexpected) {
                failures.add("unexpected exception: " + unexpected);
                Stepper.LOGGER.error("SELFTEST exception", unexpected);
            }
            Stepper.LOGGER.info(failures.isEmpty() ? "SELFTEST PASS" : "SELFTEST FAIL " + failures);
            if (MODE.equals("client")) {
                buildShowcase(server.overworld());
            } else {
                server.halt(false);
            }
        });
    }

    private void check(String name, BooleanSupplier condition) {
        boolean passed;
        try {
            passed = condition.getAsBoolean();
        } catch (RuntimeException e) {
            Stepper.LOGGER.error("SELFTEST check threw: {}", name, e);
            passed = false;
        }
        Stepper.LOGGER.info("SELFTEST {} {}", passed ? "ok  " : "FAIL", name);
        if (!passed) {
            failures.add(name);
        }
    }

    private static ShapeRegistry.Entry shapes(Block base) {
        return ShapeRegistry.forBase(base);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.parse(id));
    }

    private void runChecks(MinecraftServer server) {
        Stepper.LOGGER.info("SELFTEST counts: {} building blocks, {} shape sets", SmallStairRegistry.entries().size(), ShapeRegistry.entries().size());

        // Which blocks get which shapes.
        check("stone keeps its own stairs and slab", () -> shapes(Blocks.STONE).stepperStairs() == null && shapes(Blocks.STONE).stepperSlab() == null
                && shapes(Blocks.STONE).slabItem() == Items.STONE_SLAB && shapes(Blocks.STONE).stairsItem() == Items.STONE_STAIRS);
        check("oak planks keep oak stairs and oak slab", () -> shapes(Blocks.OAK_PLANKS).stepperStairs() == null && shapes(Blocks.OAK_PLANKS).slabItem() == Items.OAK_SLAB);
        check("stone bricks keep stone brick slab", () -> shapes(Blocks.STONE_BRICKS).stepperSlab() == null && shapes(Blocks.STONE_BRICKS).slabItem() == Items.STONE_BRICK_SLAB);
        check("quartz block keeps quartz slab", () -> shapes(Blocks.QUARTZ_BLOCK).stepperSlab() == null && shapes(Blocks.QUARTZ_BLOCK).slabItem() == Items.QUARTZ_SLAB);
        check("smooth stone gets stairs but keeps its slab", () -> shapes(Blocks.SMOOTH_STONE).stepperStairs() != null && shapes(Blocks.SMOOTH_STONE).stepperSlab() == null);
        check("end stone gets stairs and slab", () -> shapes(Blocks.END_STONE).stepperStairs() != null && shapes(Blocks.END_STONE).stepperSlab() != null);
        check("glass gets stairs, slab, vertical slab and small stairs", () -> shapes(Blocks.GLASS) != null && shapes(Blocks.GLASS).stepperStairs() != null
                && shapes(Blocks.GLASS).stepperSlab() != null && shapes(Blocks.GLASS).verticalSlab() != null);
        check("red stained glass included", () -> shapes(block("minecraft:red_stained_glass")) != null);
        check("every block gets a vertical slab", () -> ShapeRegistry.entries().stream().allMatch(entry -> entry.verticalSlab() != null));
        check("every block gets vertical stairs", () -> ShapeRegistry.entries().stream().allMatch(entry -> entry.verticalStairs() != null));
        ShapeRegistry.entries().stream().collect(java.util.stream.Collectors.groupingBy(ShapeRegistry.Entry::stairsItem)).values().stream()
                .filter(group -> group.size() > 1)
                .forEach(group -> Stepper.LOGGER.info("SELFTEST diag shared stairs: {}", group.stream().map(ShapeRegistry.Entry::baseId).toList()));
        check("no two blocks share the same stairs (their vertical stairs recipes would clash)", () ->
                ShapeRegistry.entries().stream().map(ShapeRegistry.Entry::stairsItem).distinct().count() == ShapeRegistry.entries().size());
        check("leaves are left out", () -> shapes(Blocks.OAK_LEAVES) == null);
        check("slime is left out", () -> shapes(Blocks.SLIME_BLOCK) == null);
        check("glass stairs don't hide what's behind them", () -> !shapes(Blocks.GLASS).stepperStairs().defaultBlockState().canOcclude());

        // Geometry: full stairs match vanilla stairs exactly, in every orientation.
        check("stairs shapes match vanilla stairs", () -> {
            BlockState vanilla = Blocks.STONE_STAIRS.defaultBlockState();
            for (Direction facing : Direction.Plane.HORIZONTAL) {
                for (Half half : Half.values()) {
                    for (StairsShape stairsShape : StairsShape.values()) {
                        VoxelShape expected = vanilla.setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half).setValue(StairBlock.SHAPE, stairsShape)
                                .getShape(server.overworld(), BlockPos.ZERO, CollisionContext.empty());
                        VoxelShape ours = StepperShapes.shape(StepperShapes.stair(facing, half, stairsShape));
                        if (Shapes.joinIsNotEmpty(expected, ours, BooleanOp.NOT_SAME)) {
                            Stepper.LOGGER.error("SELFTEST stairs differ at {} {} {}", facing, half, stairsShape);
                            return false;
                        }
                    }
                }
            }
            return true;
        });
        check("slab shapes match vanilla slabs", () -> {
            for (SlabType type : SlabType.values()) {
                VoxelShape expected = Blocks.STONE_SLAB.defaultBlockState().setValue(SlabBlock.TYPE, type).getShape(server.overworld(), BlockPos.ZERO, CollisionContext.empty());
                if (Shapes.joinIsNotEmpty(expected, StepperShapes.shape(StepperShapes.slab(type)), BooleanOp.NOT_SAME)) {
                    return false;
                }
            }
            return true;
        });
        check("vertical slab north is the north half", () -> StepperShapes.shape(StepperShapes.verticalSlab(Direction.NORTH)).bounds().equals(new AABB(0, 0, 0, 1, 1, 0.5)));

        check("vertical stairs north fill the north and east halves", () -> !Shapes.joinIsNotEmpty(
                Shapes.or(Shapes.box(0, 0, 0, 1, 1, 0.5), Shapes.box(0.5, 0, 0, 1, 1, 1)),
                shapes(Blocks.STONE).verticalStairs().defaultBlockState().getShape(server.overworld(), BlockPos.ZERO, CollisionContext.empty()), BooleanOp.NOT_SAME));

        // Slab mixing, through the real item placement code.
        ServerLevel level = server.overworld();
        FakePlayer player = FakePlayer.get(level);
        BlockPos base = new BlockPos(100, 150, 100);
        level.setChunkForced(base.getX() >> 4, base.getZ() >> 4, true);
        level.getChunk(base);

        mixPos = base;
        // Each slab sits on a stone block, placed by clicking the top of that block.
        for (int east = 0; east <= 6; east += 2) {
            level.setBlock(base.east(east).below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        }
        place(level, player, Items.STONE_SLAB, mixPos.below(), Direction.UP);
        check("stone slab placed as a bottom slab", () -> level.getBlockState(mixPos).is(Blocks.STONE_SLAB) && level.getBlockState(mixPos).getValue(SlabBlock.TYPE) == SlabType.BOTTOM);
        place(level, player, Items.OAK_SLAB, mixPos, Direction.UP, new Vec3(0.5, 0.5, 0.5));
        check("oak slab on a stone slab makes a mixed slab", () -> level.getBlockState(mixPos).getBlock() == MixedSlabs.SOLID
                && level.getBlockEntity(mixPos) instanceof MixedSlabBlockEntity mixed
                && mixed.bottom().is(Blocks.STONE_SLAB) && mixed.top().is(Blocks.OAK_SLAB)
                && mixed.top().getValue(SlabBlock.TYPE) == SlabType.TOP);

        samePos = base.east(2);
        place(level, player, Items.STONE_SLAB, samePos.below(), Direction.UP);
        place(level, player, Items.STONE_SLAB, samePos, Direction.UP, new Vec3(0.5, 0.5, 0.5));
        check("two stone slabs stay two halves (no vanilla double slab)", () -> level.getBlockState(samePos).getBlock() == MixedSlabs.SOLID
                && level.getBlockEntity(samePos) instanceof MixedSlabBlockEntity mixed && mixed.bottom().is(Blocks.STONE_SLAB) && mixed.top().is(Blocks.STONE_SLAB));

        BlockPos topFirstPos = base.east(4);
        // A top slab first (placed against the underside of the block above), then a bottom slab under it.
        level.setBlock(topFirstPos.above(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        place(level, player, Items.OAK_SLAB, topFirstPos.above(), Direction.DOWN);
        check("oak slab placed under a block is a top slab", () -> level.getBlockState(topFirstPos).is(Blocks.OAK_SLAB) && level.getBlockState(topFirstPos).getValue(SlabBlock.TYPE) == SlabType.TOP);
        place(level, player, Items.COBBLESTONE_SLAB, topFirstPos, Direction.DOWN, new Vec3(0.5, 0.5, 0.5));
        check("cobblestone slab fills the bottom of a top oak slab", () -> level.getBlockEntity(topFirstPos) instanceof MixedSlabBlockEntity mixed
                && mixed.bottom().is(Blocks.COBBLESTONE_SLAB) && mixed.top().is(Blocks.OAK_SLAB));

        Item glassSlab = shapes(Blocks.GLASS).slabItem();
        BlockPos glassPos = base.east(6);
        place(level, player, Items.STONE_SLAB, glassPos.below(), Direction.UP);
        place(level, player, glassSlab, glassPos, Direction.UP, new Vec3(0.5, 0.5, 0.5));
        check("glass slab on stone slab makes a see-through mixed slab", () -> level.getBlockState(glassPos).getBlock() == MixedSlabs.SEE_THROUGH
                && level.getBlockEntity(glassPos) instanceof MixedSlabBlockEntity mixed && mixed.top().getBlock() == shapes(Blocks.GLASS).stepperSlab());

        // Saving and loading keeps both halves.
        check("mixed slab survives save and load", () -> {
            MixedSlabBlockEntity original = (MixedSlabBlockEntity) level.getBlockEntity(mixPos);
            var tag = original.saveWithFullMetadata(level.registryAccess());
            var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(mixPos, level.getBlockState(mixPos), tag, level.registryAccess());
            return loaded instanceof MixedSlabBlockEntity copy && copy.bottom().is(Blocks.STONE_SLAB) && copy.top().is(Blocks.OAK_SLAB);
        });

        // Vertical slab placement: against the side you click.
        BlockPos wallPos = base.south(4);
        level.setBlock(wallPos.north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        Item verticalStone = shapes(Blocks.STONE).verticalSlabItem();
        place(level, player, verticalStone, wallPos.north(), Direction.SOUTH);
        check("vertical slab placed on a wall sits against that wall", () -> level.getBlockState(wallPos).getBlock() instanceof VerticalSlabBlock
                && level.getBlockState(wallPos).getValue(VerticalSlabBlock.FACING) == Direction.NORTH);

        // Vertical slab mixing: a second vertical slab into the empty half, by clicking the open face.
        Item verticalOak = shapes(Blocks.OAK_PLANKS).verticalSlabItem();
        Block verticalStoneBlock = shapes(Blocks.STONE).verticalSlab();
        Block verticalOakBlock = shapes(Blocks.OAK_PLANKS).verticalSlab();
        verticalMixPos = wallPos;
        place(level, player, verticalOak, verticalMixPos, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
        check("oak vertical slab beside a stone vertical slab makes a mixed slab (north + south)", () -> level.getBlockState(verticalMixPos).getBlock() == MixedSlabs.SOLID
                && level.getBlockEntity(verticalMixPos) instanceof MixedSlabBlockEntity mixed && mixed.axis() == Direction.Axis.Z
                && mixed.bottom().getBlock() == verticalStoneBlock && mixed.bottom().getValue(VerticalSlabBlock.FACING) == Direction.NORTH
                && mixed.top().getBlock() == verticalOakBlock && mixed.top().getValue(VerticalSlabBlock.FACING) == Direction.SOUTH);

        // Same kind, split east/west: a stone vertical slab against an east wall, then another into its west half.
        verticalSamePos = base.south(6);
        level.setBlock(verticalSamePos.east(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        place(level, player, verticalStone, verticalSamePos.east(), Direction.WEST);
        check("vertical slab placed on an east wall faces east", () -> level.getBlockState(verticalSamePos).getBlock() == verticalStoneBlock
                && level.getBlockState(verticalSamePos).getValue(VerticalSlabBlock.FACING) == Direction.EAST);
        place(level, player, verticalStone, verticalSamePos, Direction.WEST, new Vec3(0.5, 0.5, 0.5));
        check("two stone vertical slabs stay two halves (west + east)", () -> level.getBlockState(verticalSamePos).getBlock() == MixedSlabs.SOLID
                && level.getBlockEntity(verticalSamePos) instanceof MixedSlabBlockEntity mixed && mixed.axis() == Direction.Axis.X
                && mixed.bottom().getBlock() == verticalStoneBlock && mixed.bottom().getValue(VerticalSlabBlock.FACING) == Direction.WEST
                && mixed.top().getBlock() == verticalStoneBlock && mixed.top().getValue(VerticalSlabBlock.FACING) == Direction.EAST);

        // Glass beside stone is see-through.
        BlockPos verticalGlassPos = base.south(8);
        level.setBlock(verticalGlassPos.north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        place(level, player, verticalStone, verticalGlassPos.north(), Direction.SOUTH);
        place(level, player, shapes(Blocks.GLASS).verticalSlabItem(), verticalGlassPos, Direction.SOUTH, new Vec3(0.5, 0.5, 0.5));
        check("glass vertical slab beside stone makes a see-through mixed slab", () -> level.getBlockState(verticalGlassPos).getBlock() == MixedSlabs.SEE_THROUGH
                && level.getBlockEntity(verticalGlassPos) instanceof MixedSlabBlockEntity mixed && mixed.top().getBlock() == shapes(Blocks.GLASS).verticalSlab());

        // Clicking the top of a vertical slab still places on top, not into the slab's space.
        BlockPos topClickPos = base.south(10);
        level.setBlock(topClickPos.north(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        place(level, player, verticalStone, topClickPos.north(), Direction.SOUTH);
        place(level, player, verticalOak, topClickPos, Direction.UP, new Vec3(0.5, 1.0, 0.25));
        check("clicking the top of a vertical slab places above it", () -> level.getBlockState(topClickPos).getBlock() == verticalStoneBlock
                && level.getBlockState(topClickPos.above()).getBlock() == verticalOakBlock);

        // Vertical stairs: in the corner nearest the click.
        Item verticalStoneStairs = shapes(Blocks.STONE).verticalStairsItem();
        verticalStairPos = base.south(12);
        level.setBlock(verticalStairPos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        Direction[] corners = {Direction.WEST, Direction.NORTH, Direction.SOUTH, Direction.EAST};
        for (int corner = 0; corner < 4; corner++) {
            double clickX = corner % 2 == 0 ? 0.25 : 0.75;
            double clickZ = corner < 2 ? 0.25 : 0.75;
            Direction expected = corners[corner];
            level.setBlock(verticalStairPos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            place(level, player, verticalStoneStairs, verticalStairPos.below(), Direction.UP, new Vec3(clickX, 1.0, clickZ));
            check("vertical stairs clicked at " + clickX + ", " + clickZ + " go in the " + expected + " corner", () ->
                    level.getBlockState(verticalStairPos).getBlock() == shapes(Blocks.STONE).verticalStairs()
                    && level.getBlockState(verticalStairPos).getValue(VerticalStairBlock.FACING) == expected);
        }

        check("vertical mixed slab survives save and load (keeps its split)", () -> {
            MixedSlabBlockEntity original = (MixedSlabBlockEntity) level.getBlockEntity(verticalMixPos);
            var tag = original.saveWithFullMetadata(level.registryAccess());
            var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(verticalMixPos, level.getBlockState(verticalMixPos), tag, level.registryAccess());
            return loaded instanceof MixedSlabBlockEntity copy && copy.axis() == Direction.Axis.Z
                    && copy.bottom().getBlock() == verticalStoneBlock && copy.top().getBlock() == verticalOakBlock;
        });
        check("normal mixed slab still loads as a top/bottom split", () -> {
            MixedSlabBlockEntity original = (MixedSlabBlockEntity) level.getBlockEntity(mixPos);
            var tag = original.saveWithFullMetadata(level.registryAccess());
            var loaded = net.minecraft.world.level.block.entity.BlockEntity.loadStatic(mixPos, level.getBlockState(mixPos), tag, level.registryAccess());
            return loaded instanceof MixedSlabBlockEntity copy && copy.axis() == Direction.Axis.Y;
        });
    }

    private void runBreakChecks(MinecraftServer server) {
        ServerLevel level = server.overworld();
        FakePlayer player = FakePlayer.get(level);
        // Control: a plain vanilla block has to drop here, or the drop checks below prove nothing.
        BlockPos controlPos = mixPos.south(14);
        level.setBlock(controlPos, Blocks.OAK_PLANKS.defaultBlockState(), Block.UPDATE_ALL);
        clearItems(level, controlPos);
        player.gameMode.destroyBlock(controlPos);
        check("control: vanilla oak planks drop themselves", () -> droppedItems(level, controlPos).equals(List.of("minecraft:oak_planks x1")));

        // Breaking one half leaves the other and drops only the broken half.
        clearItems(level, mixPos);
        lookAt(player, mixPos, true);
        player.gameMode.destroyBlock(mixPos);
        check("breaking the top half leaves the stone slab", () -> level.getBlockState(mixPos).is(Blocks.STONE_SLAB) && level.getBlockState(mixPos).getValue(SlabBlock.TYPE) == SlabType.BOTTOM);
        check("breaking the top half drops one oak slab and nothing else", () -> droppedItems(level, mixPos).equals(List.of("minecraft:oak_slab x1")));

        // Stone needs a pickaxe to drop anything, same as vanilla.
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        clearItems(level, samePos);
        lookAt(player, samePos, false);
        player.gameMode.destroyBlock(samePos);
        check("breaking the bottom half leaves a top stone slab", () -> level.getBlockState(samePos).is(Blocks.STONE_SLAB) && level.getBlockState(samePos).getValue(SlabBlock.TYPE) == SlabType.TOP);
        check("breaking the bottom half drops one stone slab", () -> droppedItems(level, samePos).equals(List.of("minecraft:stone_slab x1")));

        clearItems(level, verticalStairPos);
        player.gameMode.destroyBlock(verticalStairPos);
        check("breaking vertical stairs drops one of them", () -> level.getBlockState(verticalStairPos).isAir() && droppedItems(level, verticalStairPos)
                .equals(List.of(BuiltInRegistries.ITEM.getKey(shapes(Blocks.STONE).verticalStairsItem()) + " x1")));
        for (String recipe : List.of("stone_vertical_stairs", "stone_stairs_from_vertical", "stone_vertical_stairs_stonecutting", "glass_vertical_stairs")) {
            check("recipe loaded: " + recipe, () -> server.getRecipeManager().getRecipes().stream()
                    .anyMatch(holder -> holder.id().identifier().toString().equals("stepper:minecraft/" + recipe)));
        }

        // Vertical mixed slabs: break the half you look at.
        Block verticalStoneBlock = shapes(Blocks.STONE).verticalSlab();
        String oakVerticalId = BuiltInRegistries.ITEM.getKey(shapes(Blocks.OAK_PLANKS).verticalSlabItem()).toString();
        String stoneVerticalId = BuiltInRegistries.ITEM.getKey(shapes(Blocks.STONE).verticalSlabItem()).toString();
        player.setItemInHand(InteractionHand.MAIN_HAND, ItemStack.EMPTY);
        clearItems(level, verticalMixPos);
        lookAtSide(player, verticalMixPos, Direction.SOUTH);
        check("test player is looking at the south face of the vertical mixed slab", () -> player.pick(player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit
                && hit.getBlockPos().equals(verticalMixPos) && hit.getDirection() == Direction.SOUTH);
        player.gameMode.destroyBlock(verticalMixPos);
        check("breaking the south (oak) half leaves the stone vertical slab", () -> level.getBlockState(verticalMixPos).getBlock() == verticalStoneBlock
                && level.getBlockState(verticalMixPos).getValue(VerticalSlabBlock.FACING) == Direction.NORTH);
        check("breaking the south half drops one oak vertical slab", () -> droppedItems(level, verticalMixPos).equals(List.of(oakVerticalId + " x1")));

        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.DIAMOND_PICKAXE));
        clearItems(level, verticalSamePos);
        lookAtSide(player, verticalSamePos, Direction.WEST);
        check("test player is looking at the west face of the vertical mixed slab", () -> player.pick(player.blockInteractionRange(), 1.0F, false) instanceof BlockHitResult hit
                && hit.getBlockPos().equals(verticalSamePos) && hit.getDirection() == Direction.WEST);
        player.gameMode.destroyBlock(verticalSamePos);
        check("breaking the west half leaves the east stone vertical slab", () -> level.getBlockState(verticalSamePos).getBlock() == verticalStoneBlock
                && level.getBlockState(verticalSamePos).getValue(VerticalSlabBlock.FACING) == Direction.EAST);
        check("breaking the west half drops one stone vertical slab", () -> droppedItems(level, verticalSamePos).equals(List.of(stoneVerticalId + " x1")));
    }

    /** Stand the player outside {@code side} of the block, level with its middle, looking straight at that face. */
    private static void lookAtSide(FakePlayer player, BlockPos pos, Direction side) {
        Vec3 face = Vec3.atCenterOf(pos).add(side.getStepX() * 0.5, 0, side.getStepZ() * 0.5);
        Vec3 eye = Vec3.atCenterOf(pos).add(side.getStepX() * 1.2, 0, side.getStepZ() * 1.2);
        player.snapTo(eye.x, eye.y - player.getEyeHeight(), eye.z, 0, 0);
        player.lookAt(net.minecraft.commands.arguments.EntityAnchorArgument.Anchor.EYES, face);
    }

    private static void place(ServerLevel level, FakePlayer player, Item item, BlockPos clicked, Direction face) {
        Vec3 onFace = Vec3.atCenterOf(clicked).add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
        use(level, player, item, new BlockHitResult(onFace, face, clicked, false));
    }

    /** Click a block at a spot inside it (for clicking into a slab's own space). */
    private static void place(ServerLevel level, FakePlayer player, Item item, BlockPos clicked, Direction face, Vec3 offset) {
        use(level, player, item, new BlockHitResult(Vec3.atLowerCornerOf(clicked).add(offset), face, clicked, false));
    }

    private static void use(ServerLevel level, FakePlayer player, Item item, BlockHitResult hit) {
        player.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(item, 64));
        player.snapTo(Vec3.atCenterOf(hit.getBlockPos()).add(0, 2, -2), 0, 45);
        item.useOn(new UseOnContext(player, InteractionHand.MAIN_HAND, hit));
    }

    /** Stand the player above (or below) the block, looking straight at its top (or bottom) half. */
    private static void lookAt(FakePlayer player, BlockPos pos, boolean top) {
        Vec3 eyeTarget = Vec3.atCenterOf(pos).add(0, top ? 1.5 : -1.5, 0);
        player.snapTo(eyeTarget.x, eyeTarget.y - player.getEyeHeight(), eyeTarget.z, 0, top ? 90 : -90);
    }


    private static void clearItems(ServerLevel level, BlockPos pos) {
        level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).forEach(ItemEntity::discard);
    }

    private static List<String> droppedItems(ServerLevel level, BlockPos pos) {
        return level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(3)).stream()
                .map(entity -> BuiltInRegistries.ITEM.getKey(entity.getItem().getItem()) + " x" + entity.getItem().getCount())
                .sorted()
                .toList();
    }

    /** A row of the new shapes for the client screenshot, facing the camera (the camera looks north). */
    private void buildShowcase(ServerLevel level) {
        FakePlayer player = FakePlayer.get(level);
        BlockPos floorStart = SHOWCASE.west(7).below();
        for (int x = 0; x < 15; x++) {
            for (int z = -3; z < 3; z++) {
                level.setBlock(floorStart.offset(x, 0, z), Blocks.SMOOTH_STONE.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
        List<BlockState> row = new ArrayList<>();
        row.add(shapes(Blocks.END_STONE).stepperStairs().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        row.add(shapes(Blocks.END_STONE).stepperSlab().defaultBlockState());
        row.add(shapes(Blocks.END_STONE).verticalSlab().defaultBlockState().setValue(VerticalSlabBlock.FACING, Direction.WEST));
        row.add(SmallStairRegistry.entries().stream().filter(entry -> entry.baseBlock() == Blocks.END_STONE).findFirst().orElseThrow().block().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        row.add(shapes(Blocks.GLASS).stepperStairs().defaultBlockState().setValue(StairBlock.FACING, Direction.WEST));
        row.add(shapes(block("minecraft:light_blue_stained_glass")).stepperSlab().defaultBlockState());
        row.add(shapes(Blocks.OAK_PLANKS).verticalSlab().defaultBlockState().setValue(VerticalSlabBlock.FACING, Direction.NORTH));
        for (int i = 0; i < row.size(); i++) {
            level.setBlock(SHOWCASE.west(7).east(i * 2), row.get(i), Block.UPDATE_ALL);
        }
        // Mixed slabs through the real placement code: stone + oak, stone + stone, stone + glass.
        Item[][] pairs = {
                {Items.STONE_SLAB, Items.OAK_SLAB},
                {Items.STONE_SLAB, Items.STONE_SLAB},
                {Items.BRICK_SLAB, shapes(Blocks.GLASS).slabItem()},
                {Items.OAK_SLAB, Items.DEEPSLATE_TILE_SLAB},
        };
        for (int i = 0; i < pairs.length; i++) {
            BlockPos pos = SHOWCASE.west(7).east(i * 2).south(2);
            place(level, player, pairs[i][0], pos.below(), Direction.UP);
            place(level, player, pairs[i][1], pos, Direction.UP, new Vec3(0.5, 0.5, 0.5));
        }
        // Vertical mixed slabs, split east/west so both halves face the camera: stone + oak, brick + glass.
        Block[][] verticalPairs = {
                {shapes(Blocks.STONE).verticalSlab(), shapes(Blocks.OAK_PLANKS).verticalSlab()},
                {shapes(Blocks.BRICKS).verticalSlab(), shapes(Blocks.GLASS).verticalSlab()},
        };
        for (int i = 0; i < verticalPairs.length; i++) {
            BlockPos pos = SHOWCASE.west(7).east(8 + i * 2).south(2);
            level.setBlock(pos, verticalPairs[i][0].defaultBlockState().setValue(VerticalSlabBlock.FACING, Direction.WEST), Block.UPDATE_ALL);
            place(level, player, verticalPairs[i][1].asItem(), pos, Direction.EAST, new Vec3(0.5, 0.5, 0.5));
        }
        // Vertical stairs, notch toward the camera: end stone, oak planks, glass and, with other mods
        // installed, one of their blocks.
        List<Block> verticalStairBases = new ArrayList<>(List.of(Blocks.END_STONE, Blocks.OAK_PLANKS, Blocks.GLASS));
        ShapeRegistry.entries().stream().filter(entry -> !entry.baseId().getNamespace().equals("minecraft") && entry.verticalStairs() != null)
                .findFirst().ifPresent(entry -> {
                    Stepper.LOGGER.info("SELFTEST showcase modded block: {}", entry.baseId());
                    verticalStairBases.add(entry.baseBlock());
                });
        for (int i = 0; i < verticalStairBases.size(); i++) {
            level.setBlock(SHOWCASE.west(3).east(i * 2).north(2), shapes(verticalStairBases.get(i)).verticalStairs().defaultBlockState()
                    .setValue(VerticalStairBlock.FACING, i % 2 == 1 ? Direction.EAST : Direction.SOUTH), Block.UPDATE_ALL);
        }
        Stepper.LOGGER.info("SELFTEST showcase built");
    }
}
