package com.goodcontent.smolderingblocks.gametest;

import com.goodcontent.smolderingblocks.*;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.gametest.PrefixGameTestTemplate;

@PrefixGameTestTemplate(false)
public final class FireGameTests {
    private static BlockPos pos(GameTestHelper helper) { return helper.absolutePos(new BlockPos(3, 2, 3)); }

    private static RemnantMemory remnant(GameTestHelper helper, BlockPos pos, BlockState source) {
        if (!helper.getLevel().getBlockState(pos).is(FireBlocks.REMNANT.get())) helper.fail("not a source remnant at " + pos);
        if (!(helper.getLevel().getBlockEntity(pos) instanceof RemnantMemory)) helper.fail("source memory missing");
        RemnantMemory memory = (RemnantMemory) helper.getLevel().getBlockEntity(pos);
        if (memory.source() != source) helper.fail("source state lost: " + memory.source() + " expected " + source);
        return memory;
    }

    private static void nativeFire(GameTestHelper helper, BlockPos target) {
        BlockPos fire = target.west();
        helper.getLevel().setBlock(fire.below(), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(fire, Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
        // Exercise the real native tick/flammability/consumption/callback path, deterministically.
        ((FireBlock) Blocks.FIRE).tick(Blocks.FIRE.defaultBlockState(), helper.getLevel(), fire, new ZeroRandom());
    }

    private static final class ZeroRandom extends LegacyRandomSource {
        ZeroRandom() { super(0); }
        @Override public int nextInt(int bound) { return 0; }
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void nativeFireConsumptionCharsWithoutOriginalLoot(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        int drops = helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).size();
        nativeFire(helper, pos);
        remnant(helper, pos, source);
        if (helper.getLevel().getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(2)).size() != drops) {
            helper.fail("fire conversion generated destruction loot");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void nativeFireCannotConsumeContainerOrContents(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        helper.getLevel().setBlock(pos, Blocks.CHEST.defaultBlockState(), Block.UPDATE_ALL);
        ChestBlockEntity chest = (ChestBlockEntity) helper.getLevel().getBlockEntity(pos);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 7));
        nativeFire(helper, pos);
        if (!helper.getLevel().getBlockState(pos).is(Blocks.CHEST)
                || helper.getLevel().getBlockEntity(pos) != chest
                || chest.getItem(0).getCount() != 7 || !chest.getItem(0).is(Items.DIAMOND)) helper.fail("container changed");
        if (FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("direct container ignition accepted");
        // Unlike a chest, bee nests have positive native flammability. This positive control
        // would actually be consumed without the protection hook.
        BlockPos nest = pos.east(3);
        helper.getLevel().setBlock(nest, Blocks.BEE_NEST.defaultBlockState(), Block.UPDATE_ALL);
        var nestEntity = helper.getLevel().getBlockEntity(nest);
        if (nestEntity == null || helper.getLevel().getBlockState(nest)
                .getFlammability(helper.getLevel(), nest, Direction.WEST) <= 0) helper.fail("flammable BE fixture invalid");
        nestEntity.getPersistentData().putString("source_probe", "contents_must_survive");
        nativeFire(helper, nest);
        if (!helper.getLevel().getBlockState(nest).is(Blocks.BEE_NEST)
                || helper.getLevel().getBlockEntity(nest) != nestEntity
                || !nestEntity.getPersistentData().getString("source_probe").equals("contents_must_survive")) {
            helper.fail("native consumption changed a genuinely flammable block entity");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void sourceStairsRetainStateAndCollision(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST);
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        var shape = source.getCollisionShape(helper.getLevel(), pos);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("stair did not ignite");
        remnant(helper, pos, source);
        if (net.minecraft.world.phys.shapes.Shapes.joinIsNotEmpty(shape,
                helper.getLevel().getBlockState(pos).getCollisionShape(helper.getLevel(), pos),
                net.minecraft.world.phys.shapes.BooleanOp.NOT_SAME)) helper.fail("collision changed");
        // The source-state memory and replacement's fluid must agree for waterlogged geometry.
        BlockPos wet = pos.east(2);
        BlockState wetSource = source.setValue(BlockStateProperties.WATERLOGGED, true);
        helper.getLevel().setBlock(wet, wetSource, Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), wet)) helper.fail("waterlogged stair did not convert");
        remnant(helper, wet, wetSource);
        BlockState wetRemnant = helper.getLevel().getBlockState(wet);
        if (!wetRemnant.getValue(BlockStateProperties.WATERLOGGED)
                || !wetRemnant.getFluidState().is(net.minecraft.tags.FluidTags.WATER)) {
            helper.fail("waterlogged source lost its fluid");
        }
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void plantsRetainOwnSpeciesAndTallHalf(GameTestHelper helper) {
        BlockPos lower = pos(helper);
        helper.getLevel().setBlock(lower.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        BlockState source = Blocks.TALL_GRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER);
        helper.getLevel().setBlock(lower, source, Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
        helper.getLevel().setBlock(lower.above(), source.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), 18);
        if (!FireEvents.tryIgnite(helper.getLevel(), lower)) helper.fail("tall grass did not ignite");
        remnant(helper, lower, source);
        BlockPos flower = lower.east(2);
        helper.getLevel().setBlock(flower.below(), Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(flower, Blocks.DANDELION.defaultBlockState(), Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), flower)) helper.fail("flower tag admission failed");
        remnant(helper, flower, Blocks.DANDELION.defaultBlockState());
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void moddedFixtureRetainsOriginalIdentity(GameTestHelper helper) {
        Block fixture = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("fire_fixture", "violet_wood"));
        if (fixture == null || fixture == Blocks.AIR) { helper.fail("fixture missing"); return; }
        BlockPos pos = pos(helper);
        helper.getLevel().setBlock(pos, fixture.defaultBlockState(), Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("fixture did not ignite");
        remnant(helper, pos, fixture.defaultBlockState());
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void sourceMemoryRoundTripsDiskAndNetworkTags(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true);
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("trapdoor did not ignite");
        RemnantMemory memory = remnant(helper, pos, source);
        CompoundTag saved = memory.saveWithoutMetadata();
        RemnantMemory restored = new RemnantMemory(pos, helper.getLevel().getBlockState(pos));
        restored.load(saved);
        if (restored.source() != source) helper.fail("save source state lost");
        if (!saved.equals(memory.getUpdateTag()) || memory.getUpdatePacket() == null) helper.fail("network tag missing source");
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void scheduledFinishAndRepeatedNativeFireLeaveRemnant(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_LEAVES.defaultBlockState();
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("leaves did not ignite");
        helper.runAfterDelay(FireConfig.SMOLDER_TICKS.get() + 5, () -> {
            remnant(helper, pos, source);
            if (helper.getLevel().getBlockState(pos).getValue(RemnantBlock.SMOLDERING)) helper.fail("scheduled finish did not run");
            nativeFire(helper, pos);
            remnant(helper, pos, source);
            if (FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("charred remnant reignited");
            helper.succeed();
        });
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void smolderSustainsNativeFireButCannotBeConsumed(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_PLANKS.defaultBlockState();
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("planks did not ignite");
        if (helper.getLevel().getBlockState(pos).getFireSpreadSpeed(helper.getLevel(), pos, Direction.UP) <= 0) helper.fail("no native fire support");
        nativeFire(helper, pos);
        remnant(helper, pos, source);
        helper.succeed();
    }

    // Keep the generated-tree arena setup separate from the common-fuel batch. This is
    // fixture scheduling, not a production performance repair or relaxed log threshold.
    @GameTest(batch = "dynamic_tree_deferral", templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 300)
    public static void dynamicTreeIntegrationIsExplicitlyDeferred(GameTestHelper helper) {
        if (!ModList.get().isLoaded("dynamictrees")) { helper.fail("Dynamic Trees fixture missing"); return; }
        Species species = Species.REGISTRY.getAll().stream()
                .filter(candidate -> candidate.getRegistryName() != null && candidate.getRegistryName().getPath().equals("oak"))
                .findFirst().orElseThrow();
        BlockPos root = helper.absolutePos(new BlockPos(8, 2, 8));
        for (BlockPos clear : BlockPos.betweenClosed(root.offset(-3, 0, -3), root.offset(3, 22, 3))) {
            helper.getLevel().setBlock(clear, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
        }
        helper.getLevel().setBlock(root.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(root, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(root.above(), species.getSapling().orElseThrow().defaultBlockState(), Block.UPDATE_ALL);
        if (!species.transitionToTree(helper.getLevel(), root.above()) || !TreeHelper.isBranch(helper.getLevel().getBlockState(root.above()))) {
            helper.fail("tree fixture did not generate"); return;
        }
        BlockState before = helper.getLevel().getBlockState(root.above());
        if (!CharredRemnants.isDynamicTree(before)
                || !CharredRemnants.isDynamicTree(helper.getLevel().getBlockState(root))
                || !CharredRemnants.isDynamicTree(species.getLeavesProperties().getDynamicLeavesState())
                || !CharredRemnants.isDynamicTree(species.getSapling().orElseThrow().defaultBlockState())) {
            helper.fail("DT tree-part deferral missing");
        }
        if (FireEvents.tryIgnite(helper.getLevel(), root.above())) helper.fail("deferred branch admitted");
        if (helper.getLevel().getBlockState(root.above()) != before) helper.fail("deferred tree changed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void protectedTagPreventsNativeConsumption(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        helper.getLevel().setBlock(pos, Blocks.WHITE_WOOL.defaultBlockState(), Block.UPDATE_ALL);
        if (!CharredRemnants.isProtected(helper.getLevel().getBlockState(pos))) helper.fail("fixture protected tag missing");
        nativeFire(helper, pos);
        if (!helper.getLevel().getBlockState(pos).is(Blocks.WHITE_WOOL)) helper.fail("protected fuel consumed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void unsupportedCarpetKeepsNativeConsumption(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        helper.getLevel().setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        helper.getLevel().setBlock(pos, Blocks.RED_CARPET.defaultBlockState(), Block.UPDATE_ALL);
        if (CharredRemnants.supports(helper.getLevel().getBlockState(pos), helper.getLevel(), pos)) helper.fail("unsupported carpet admitted");
        nativeFire(helper, pos);
        if (helper.getLevel().getBlockState(pos).is(Blocks.RED_CARPET)
                || CharredRemnants.isRemnant(helper.getLevel().getBlockState(pos))) helper.fail("native unsupported fuel path changed");
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void tntKeepsNativeFuse(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        helper.getLevel().setBlock(pos, Blocks.TNT.defaultBlockState(), Block.UPDATE_ALL);
        nativeFire(helper, pos);
        var primed = helper.getLevel().getEntitiesOfClass(net.minecraft.world.entity.item.PrimedTnt.class, new AABB(pos).inflate(2));
        if (primed.isEmpty() || CharredRemnants.isRemnant(helper.getLevel().getBlockState(pos))) helper.fail("native TNT fuse suppressed");
        primed.forEach(net.minecraft.world.entity.Entity::discard); // Never explode into another active fixture.
        helper.succeed();
    }

    private FireGameTests() {}
}
