package com.bettercontent.betterwildfire.gametest;

import com.bettercontent.betterwildfire.FireBlocks;
import com.bettercontent.betterwildfire.FireEvents;
import com.bettercontent.betterwildfire.GroundMemory;
import com.bettercontent.betterwildfire.DynamicTreeFire;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.entity.FallingTreeEntity;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraftforge.fml.ModList;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class FireGameTests {
    @GameTest(templateNamespace = "better_wildfire", template = "empty", timeoutTicks = 200)
    public static void grassBurnsAndRemembersBareDirt(GameTestHelper helper) {
        BlockPos pos = helper.absolutePos(new BlockPos(1, 2, 1));
        helper.getLevel().setBlockAndUpdate(pos, Blocks.GRASS_BLOCK.defaultBlockState());
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("grass did not ignite");
        if (!helper.getLevel().getBlockState(pos).is(FireBlocks.block(FireBlocks.Shape.GROUND, true))) {
            helper.fail("grass did not become smoldering ground");
        }
        if (!(helper.getLevel().getBlockEntity(pos) instanceof GroundMemory memory) ||
                !memory.recovery().toString().equals("minecraft:dirt")) {
            helper.fail("burning ground did not remember bare dirt");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "better_wildfire", template = "empty", timeoutTicks = 200)
    public static void stairKeepsDirectionAndInventoryIsProtected(GameTestHelper helper) {
        BlockPos stairPos = helper.absolutePos(new BlockPos(2, 2, 2));
        helper.getLevel().setBlockAndUpdate(stairPos,
                Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        if (!FireEvents.tryIgnite(helper.getLevel(), stairPos)) helper.fail("oak stair did not ignite");
        var result = helper.getLevel().getBlockState(stairPos);
        if (!result.is(FireBlocks.block(FireBlocks.Shape.STAIRS, true)) ||
                result.getValue(BlockStateProperties.HORIZONTAL_FACING) != Direction.EAST) {
            helper.fail("normalized stair lost its facing");
        }
        BlockPos chestPos = stairPos.east(2);
        helper.getLevel().setBlockAndUpdate(chestPos, Blocks.CHEST.defaultBlockState());
        if (FireEvents.tryIgnite(helper.getLevel(), chestPos)) helper.fail("inventory block ignited");
        helper.succeed();
    }

    @GameTest(templateNamespace = "better_wildfire", template = "empty", timeoutTicks = 200)
    public static void fixtureModWoodUsesNormalizedSolid(GameTestHelper helper) {
        var fixture = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("fire_fixture", "violet_wood"));
        if (fixture == null || fixture == Blocks.AIR) helper.fail("fixture mod did not load");
        BlockPos pos = helper.absolutePos(new BlockPos(3, 2, 3));
        helper.getLevel().setBlockAndUpdate(pos, fixture.defaultBlockState());
        if (!FireEvents.tryIgnite(helper.getLevel(), pos) ||
                !helper.getLevel().getBlockState(pos).is(FireBlocks.block(FireBlocks.Shape.SOLID, true))) {
            helper.fail("modded fixture wood did not use normalized burnt solid");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "better_wildfire", template = "empty", timeoutTicks = 200)
    public static void doorBurnsAsOneTwoBlockShape(GameTestHelper helper) {
        BlockPos lower = helper.absolutePos(new BlockPos(5, 2, 5));
        helper.getLevel().setBlock(lower.below(), Blocks.STONE.defaultBlockState(), 3);
        helper.getLevel().setBlock(lower.above(), Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 18);
        helper.getLevel().setBlock(lower, Blocks.OAK_DOOR.defaultBlockState()
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), 18);
        var beforeLower = helper.getLevel().getBlockState(lower);
        var beforeUpper = helper.getLevel().getBlockState(lower.above());
        if (!FireEvents.tryIgnite(helper.getLevel(), lower)) helper.fail("door did not ignite: lower="
                + beforeLower + " upper=" + beforeUpper + " raining=" + helper.getLevel().isRainingAt(lower.above()));
        if (!helper.getLevel().getBlockState(lower).is(FireBlocks.block(FireBlocks.Shape.DOOR, true)) ||
                !helper.getLevel().getBlockState(lower.above()).is(FireBlocks.block(FireBlocks.Shape.DOOR, true))) {
            helper.fail("burning door lost one half: lower=" + helper.getLevel().getBlockState(lower)
                    + " upper=" + helper.getLevel().getBlockState(lower.above()));
        }
        FireEvents.advance(helper.getLevel(), lower, FireBlocks.Shape.DOOR, helper.getLevel().random);
        if (!helper.getLevel().getBlockState(lower).is(FireBlocks.block(FireBlocks.Shape.DOOR, false)) ||
                !helper.getLevel().getBlockState(lower.above()).is(FireBlocks.block(FireBlocks.Shape.DOOR, false))) {
            helper.fail("burnt door lost one half");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "better_wildfire", template = "empty", timeoutTicks = 300)
    public static void dynamicTreeFireCreatesFallingTree(GameTestHelper helper) {
        if (!ModList.get().isLoaded("dynamictrees")) { helper.fail("Required Dynamic Trees fixture is missing"); return; }
        Species species = Species.REGISTRY.getAll().stream()
                .filter(candidate -> candidate.getRegistryName() != null &&
                        candidate.getRegistryName().getPath().equals("oak"))
                .findFirst().orElseThrow();
        var sapling = species.getSapling().orElseThrow();
        BlockPos root = helper.absolutePos(new BlockPos(8, 2, 8));
        for (BlockPos clear : BlockPos.betweenClosed(root.offset(-3, 0, -3), root.offset(3, 22, 3))) {
            helper.getLevel().setBlock(clear, Blocks.AIR.defaultBlockState(), 3);
        }
        helper.getLevel().setBlockAndUpdate(root.below(), Blocks.STONE.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(root, Blocks.GRASS_BLOCK.defaultBlockState());
        helper.getLevel().setBlockAndUpdate(root.above(), sapling.defaultBlockState());
        boolean transitioned = species.transitionToTree(helper.getLevel(), root.above());
        if (!transitioned ||
                !TreeHelper.isBranch(helper.getLevel().getBlockState(root.above()))) {
            helper.fail("fixture Dynamic Tree did not generate: species=" + species.getRegistryName()
                    + " transitioned=" + transitioned + " root=" + helper.getLevel().getBlockState(root)
                    + " above=" + helper.getLevel().getBlockState(root.above()));
        }
        if (!FireEvents.tryIgnite(helper.getLevel(), root.above())) helper.fail("fire did not fell Dynamic Tree");
        if (helper.getLevel().getEntitiesOfClass(FallingTreeEntity.class,
                new AABB(root).inflate(16)).isEmpty()) helper.fail("Dynamic Tree vanished without falling entity");
        helper.succeed();
    }

    private FireGameTests() {}
}
