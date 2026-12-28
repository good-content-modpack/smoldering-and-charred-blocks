package com.goodcontent.smolderingblocks.gametest;

import com.goodcontent.smolderingblocks.*;
import com.ferreusveritas.dynamictrees.api.TreeHelper;
import com.ferreusveritas.dynamictrees.tree.species.Species;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.Arrow;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.*;
import net.minecraft.world.level.block.entity.ChestBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.DoorHingeSide;
import net.minecraft.world.level.levelgen.LegacyRandomSource;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.ticks.SavedTick;
import net.minecraft.world.ticks.TickPriority;
import net.minecraftforge.common.MinecraftForge;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.EventPriority;
import net.minecraftforge.eventbus.api.SubscribeEvent;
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
        remnant(helper, lower.above(), source.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        BlockPos door = lower.east(4);
        helper.getLevel().setBlock(door.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_ALL);
        BlockState bottomDoor = Blocks.OAK_DOOR.defaultBlockState();
        BlockState topDoor = bottomDoor.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER);
        helper.getLevel().setBlock(door,bottomDoor,Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
        helper.getLevel().setBlock(door.above(),topDoor,Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_CLIENTS);
        if (!FireEvents.tryIgnite(helper.getLevel(),door.above())) helper.fail("complete door did not ignite from upper half");
        remnant(helper,door,bottomDoor);
        remnant(helper,door.above(),topDoor);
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
        CompoundTag unavailable = saved.getCompound("Source").copy();
        unavailable.putString("Name", "missing_provider:trapdoor");
        CompoundTag unknown = saved.copy(); unknown.put("Source", unavailable);
        memory.load(unknown);
        BlockState shell = helper.getLevel().getBlockState(pos);
        if (!memory.needsRecovery() || !memory.saveWithoutMetadata().get("Source").equals(unavailable)
                || shell.getShape(helper.getLevel(), pos, CollisionContext.empty()).isEmpty()
                || !shell.getCollisionShape(helper.getLevel(), pos, CollisionContext.empty()).isEmpty())
            helper.fail("unavailable source must retain all properties and be targetable without adding collision");
        memory.setSource(source);
        if (memory.needsRecovery() || !memory.saveWithoutMetadata().get("Source").equals(saved.get("Source")))
            helper.fail("accepted source replacement did not clear opaque recovery data");
        helper.succeed();
    }

    @GameTest(templateNamespace = "smoldering_blocks", template = "empty", timeoutTicks = 200)
    public static void scheduledFinishAndRepeatedNativeFireLeaveRemnant(GameTestHelper helper) {
        BlockPos pos = pos(helper);
        BlockState source = Blocks.OAK_LEAVES.defaultBlockState();
        helper.getLevel().setBlock(pos, source, Block.UPDATE_ALL);
        if (!FireEvents.tryIgnite(helper.getLevel(), pos)) helper.fail("leaves did not ignite");
        checkPendingLegacyDoors(helper, pos.above(4));
        for (boolean smoldering : new boolean[]{false,true}) {
            BlockPos legacyLeaf = pos.offset(smoldering ? 4 : 2,0,3);
            Block legacyBlock = FireBlocks.block(FireBlocks.Shape.LEAVES,smoldering);
            helper.getLevel().setBlock(legacyLeaf,legacyBlock.defaultBlockState(),Block.UPDATE_CLIENTS);
            helper.getLevel().setBlock(legacyLeaf.below(),Blocks.OAK_LOG.defaultBlockState(),Block.UPDATE_ALL);
            if (helper.getLevel().getBlockState(legacyLeaf).getValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE) != 1)
                helper.fail("legacy leaves did not recognize support");
            if (!FireEvents.tryIgnite(helper.getLevel(),legacyLeaf.below())) helper.fail("support log did not char");
            var after = helper.getLevel().getBlockState(legacyLeaf);
            if (!after.is(legacyBlock) || after.getValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE) <= 1)
                helper.fail("neighbor shape update must change distance without triggering burnout");
        }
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
        checkLightningAdmission(helper, pos.above(5));
        checkArrowImpactAdmission(helper, pos.above(26));
        helper.succeed();
    }

    private static void checkPendingLegacyDoors(GameTestHelper helper, BlockPos base) {
        var level = helper.getLevel();
        Block smoldering = FireBlocks.block(FireBlocks.Shape.DOOR, true), burnt = FireBlocks.block(FireBlocks.Shape.DOOR, false);
        BlockState lower = smoldering.defaultBlockState().setValue(DoorBlock.FACING, Direction.EAST)
            .setValue(DoorBlock.HINGE, DoorHingeSide.RIGHT).setValue(DoorBlock.OPEN, true).setValue(DoorBlock.POWERED, true);
        BlockState upper = lower.setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        for (BlockPos lowerPos : new BlockPos[]{base, base.east(2)}) {
            level.setBlockAndUpdate(lowerPos.below(), Blocks.STONE.defaultBlockState());
            level.setBlock(lowerPos, NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), NbtUtils.writeBlockState(lower)), flags);
            level.setBlock(lowerPos.above(), NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(), NbtUtils.writeBlockState(upper)), flags);
            BlockPos scheduled = lowerPos.equals(base) ? lowerPos : lowerPos.above();
            var encoded = new SavedTick<>(smoldering, scheduled, 1, TickPriority.NORMAL)
                .save(block -> BuiltInRegistries.BLOCK.getKey(block).toString());
            var restored = SavedTick.loadTick(encoded, name -> BuiltInRegistries.BLOCK.getOptional(new ResourceLocation(name))).orElseThrow();
            level.getBlockTicks().schedule(restored.unpack(level.getGameTime(), level.nextSubTickCount()));
        }
        helper.runAfterDelay(3, () -> {
            for (BlockPos lowerPos : new BlockPos[]{base, base.east(2)}) {
                for (BlockPos pos : new BlockPos[]{lowerPos, lowerPos.above()}) {
                    var state = level.getBlockState(pos);
                    if (!state.is(burnt) || state.getValue(DoorBlock.HALF) != (pos.equals(lowerPos) ? DoubleBlockHalf.LOWER : DoubleBlockHalf.UPPER)
                            || state.getValue(DoorBlock.FACING) != Direction.EAST || state.getValue(DoorBlock.HINGE) != DoorHingeSide.RIGHT
                            || !state.getValue(DoorBlock.POWERED) || !state.getValue(DoorBlock.OPEN)) helper.fail("legacy pending tick damaged the door pair");
                }
            }
        });
    }

    public static final class ImpactVeto {
        private final Entity cancelled;
        private final Arrow stopped;
        int rejected;
        ImpactVeto(Entity cancelled, Arrow stopped) { this.cancelled = cancelled; this.stopped = stopped; }
        @SubscribeEvent(priority = EventPriority.LOWEST) public void join(EntityJoinLevelEvent event) {
            if (event.getEntity() == cancelled && cancelled instanceof LightningBolt) { event.setCanceled(true); rejected++; }
        }
        @SubscribeEvent(priority = EventPriority.LOWEST) public void impact(ProjectileImpactEvent event) {
            if (!(event.getRayTraceResult() instanceof BlockHitResult)) return;
            if (event.getProjectile() == cancelled) { event.setCanceled(true); rejected++; }
            if (event.getProjectile() == stopped) { event.setImpactResult(ProjectileImpactEvent.ImpactResult.STOP_AT_CURRENT_NO_DAMAGE); rejected++; }
        }
    }

    private static void checkLightningAdmission(GameTestHelper helper, BlockPos center) {
        var level = helper.getLevel();
        LightningBolt cancelled = bolt(level, center, false), visual = bolt(level, center.above(6), true), allowed = bolt(level, center.above(12), false);
        var veto = new ImpactVeto(cancelled, null); MinecraftForge.EVENT_BUS.register(veto);
        try {
            boolean present = level.addFreshEntity(cancelled);
            if (present || veto.rejected != 1 || anyCharredFuel(level, center)) helper.fail("cancelled bolt left permanent changes");
            if (!level.addFreshEntity(visual) || !level.addFreshEntity(allowed)) helper.fail("bolt controls were not admitted");
            visual.tick(); allowed.tick(); // Real native tick on admitted entities only.
            if (anyCharredFuel(level, center.above(6)) || !anyCharredFuel(level, center.above(12)))
                helper.fail("visual lightning must be inert while an actual admitted strike can char fuel");
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto); cancelled.discard(); visual.discard(); allowed.discard();
        }
    }

    private static LightningBolt bolt(ServerLevel level, BlockPos center, boolean visual) {
        for (BlockPos fuel : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2)))
            level.setBlockAndUpdate(fuel, Blocks.OAK_PLANKS.defaultBlockState());
        var bolt = EntityType.LIGHTNING_BOLT.create(level);
        bolt.setPos(center.getX() + .5, center.getY(), center.getZ() + .5);
        bolt.setVisualOnly(visual);
        return bolt;
    }

    private static boolean anyCharredFuel(ServerLevel level, BlockPos center) {
        for (BlockPos fuel : BlockPos.betweenClosed(center.offset(-2, 0, -2), center.offset(2, 0, 2)))
            if (CharredRemnants.isRemnant(level.getBlockState(fuel))) return true;
        return false;
    }

    private static void checkArrowImpactAdmission(GameTestHelper helper, BlockPos target) {
        var level = helper.getLevel();
        Arrow cancelled = arrow(level, target), stopped = arrow(level, target.above(3)), allowed = arrow(level, target.above(6));
        var veto = new ImpactVeto(cancelled, stopped); MinecraftForge.EVENT_BUS.register(veto);
        try {
            for (Arrow shot : new Arrow[]{cancelled, stopped, allowed}) {
                if (!level.addFreshEntity(shot)) helper.fail("arrow control was not admitted");
                shot.tick(); // Perform a native collision, including Forge impact resolution.
            }
            if (veto.rejected != 2 || !level.getBlockState(target).is(Blocks.OAK_PLANKS)
                    || !level.getBlockState(target.above(3)).is(Blocks.OAK_PLANKS)
                    || !CharredRemnants.isRemnant(level.getBlockState(target.above(6))))
                helper.fail("only the accepted native flaming arrow block hit may replace the target; vetoes=" + veto.rejected
                        + " cancelled=" + level.getBlockState(target) + " stopped=" + level.getBlockState(target.above(3))
                        + " allowed=" + level.getBlockState(target.above(6)) + " burning=" + allowed.isOnFire());
        } finally {
            MinecraftForge.EVENT_BUS.unregister(veto); cancelled.discard(); stopped.discard(); allowed.discard();
        }
    }

    private static Arrow arrow(ServerLevel level, BlockPos target) {
        // The fixture can intersect generated terrain above the small template. An
        // arrow starting inside a solid goes in-ground without any Forge impact.
        for (BlockPos lane : new BlockPos[]{target.west(2), target.west(), target}) {
            if (level.getBlockEntity(lane) != null) throw new IllegalStateException("Occupied arrow lane " + lane);
            level.setBlockAndUpdate(lane, lane.equals(target) ? Blocks.OAK_PLANKS.defaultBlockState() : Blocks.AIR.defaultBlockState());
        }
        var arrow = EntityType.ARROW.create(level);
        arrow.setPos(target.getX() - 1.5, target.getY() + .5, target.getZ() + .5);
        arrow.setDeltaMovement(2.5, 0, 0);
        arrow.setNoGravity(true);
        arrow.setSecondsOnFire(5);
        var ray = level.clip(new net.minecraft.world.level.ClipContext(arrow.position(), arrow.position().add(arrow.getDeltaMovement()),
                net.minecraft.world.level.ClipContext.Block.COLLIDER, net.minecraft.world.level.ClipContext.Fluid.NONE, arrow));
        if (ray.getType() != net.minecraft.world.phys.HitResult.Type.BLOCK || !ray.getBlockPos().equals(target))
            throw new IllegalStateException("Arrow lane misses target " + target + ": " + ray);
        return arrow;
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
