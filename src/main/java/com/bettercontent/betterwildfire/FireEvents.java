package com.bettercontent.betterwildfire;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.GrassBlock;
import net.minecraft.world.level.block.BushBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FenceGateBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.ModList;
import net.minecraftforge.registries.ForgeRegistries;

public final class FireEvents {
    private static final TagKey<Block> GROUND = tag("burnable_ground");
    private static final TagKey<Block> PLANTS = tag("burnable_plants");
    private static final TagKey<Block> PROTECTED = tag("protected");
    private static final Map<ServerLevel, Integer> IGNITIONS = new HashMap<>();
    private static final Direction[] NEIGHBORS = Direction.values();

    private static TagKey<Block> tag(String path) {
        return TagKey.create(Registries.BLOCK, new ResourceLocation(BetterContentFire.ID, path));
    }

    @SubscribeEvent
    public static void levelTick(TickEvent.LevelTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !(event.level instanceof ServerLevel level)) return;
        IGNITIONS.put(level, 0);
        if (level.getGameTime() % 10 != 0) return;
        int inspected = 0;
        for (ServerPlayer player : level.players()) {
            BlockPos center = player.blockPosition();
            for (int y = -3; y <= 3; y++) {
            for (int x = -12; x <= 12; x++) {
                    for (int z = -12; z <= 12; z++) {
                        if (++inspected > 12000) return;
                        BlockPos firePos = center.offset(x, y, z);
                        if (!level.hasChunkAt(firePos) || !level.getBlockState(firePos).is(Blocks.FIRE)) continue;
                        if (level.isRainingAt(firePos)) {
                            level.setBlock(firePos, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
                            continue;
                        }
                        for (Direction side : NEIGHBORS) {
                            BlockPos candidate = firePos.relative(side);
                            if (level.random.nextDouble() < chance(level, candidate) && tryIgnite(level, candidate)) {
                                if (exhausted(level)) return;
                            }
                            if (side.getAxis().isHorizontal()) {
                                BlockPos ground = candidate.below();
                                if (level.random.nextDouble() < chance(level, ground) && tryIgnite(level, ground)) {
                                    if (exhausted(level)) return;
                                }
                            }
                        }
                    }
                }
            }
        }
    }

    @SubscribeEvent
    public static void lightning(EntityJoinLevelEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level) || !(event.getEntity() instanceof LightningBolt bolt)) return;
        BlockPos center = bolt.blockPosition();
        for (BlockPos nearby : BlockPos.betweenClosed(center.offset(-2, -1, -2), center.offset(2, 1, 2))) {
            if (level.random.nextDouble() < 0.6) tryIgnite(level, nearby.immutable());
        }
    }

    @SubscribeEvent
    public static void flamingArrow(ProjectileImpactEvent event) {
        if (!(event.getProjectile().level() instanceof ServerLevel level) ||
                !(event.getProjectile() instanceof AbstractArrow arrow) || !arrow.isOnFire() ||
                !(event.getRayTraceResult() instanceof BlockHitResult hit)) return;
        tryIgnite(level, hit.getBlockPos());
    }

    public static boolean tryIgnite(ServerLevel level, BlockPos pos) {
        if (!level.hasChunkAt(pos) || level.isRainingAt(pos.above()) || exhausted(level)) return false;
        BlockState source = level.getBlockState(pos);
        if (source.is(PROTECTED) || source.hasBlockEntity() || FireBlocks.isScorched(source.getBlock())) return false;
        if (ModList.get().isLoaded("dynamictrees") && DynamicTreeFire.tryFell(level, pos, source)) {
            spend(level);
            return true;
        }
        Optional<FireBlocks.Shape> shape = shape(source, level, pos);
        if (shape.isEmpty()) return false;
        if (shape.get() == FireBlocks.Shape.DOOR) {
            if (!replaceDoorPair(level, pos, source, true)) return false;
            spend(level);
            return true;
        }
        ResourceLocation recovery = recoveryTarget(source);
        BlockState replacement = copySharedProperties(source, FireBlocks.block(shape.get(), true).defaultBlockState());
        if (shape.get() == FireBlocks.Shape.LEAVES) level.destroyBlock(pos, true);
        if (!level.setBlock(pos, replacement, Block.UPDATE_ALL)) return false;
        if (shape.get() == FireBlocks.Shape.GROUND && level.getBlockEntity(pos) instanceof GroundMemory memory) {
            memory.setRecovery(recovery);
        }
        if ((shape.get() == FireBlocks.Shape.GROUND || shape.get() == FireBlocks.Shape.SOLID)
                && level.getBlockState(pos.above()).isAir()) {
            level.setBlock(pos.above(), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
        }
        level.scheduleTick(pos, replacement.getBlock(), FireConfig.SMOLDER_TICKS.get());
        spend(level);
        return true;
    }

    public static void advance(ServerLevel level, BlockPos pos, FireBlocks.Shape shape, RandomSource random) {
        BlockState source = level.getBlockState(pos);
        if (!source.is(FireBlocks.block(shape, true))) return;
        ResourceLocation recovery = shape == FireBlocks.Shape.GROUND && level.getBlockEntity(pos) instanceof GroundMemory memory
                ? memory.recovery() : new ResourceLocation("minecraft", "dirt");
        if (!level.isRainingAt(pos.above()) && playersNear(level, pos)) {
            for (Direction direction : NEIGHBORS) {
                BlockPos neighbor = pos.relative(direction);
                if (random.nextDouble() < chance(level, neighbor)) tryIgnite(level, neighbor);
            }
        }
        if (shape == FireBlocks.Shape.DOOR) {
            replaceDoorPair(level, pos, source, false);
            return;
        }
        level.setBlock(pos, copySharedProperties(source, FireBlocks.block(shape, false).defaultBlockState()), Block.UPDATE_ALL);
        if (shape == FireBlocks.Shape.GROUND && level.getBlockEntity(pos) instanceof GroundMemory memory) {
            memory.setRecovery(recovery);
        }
    }

    public static void recoverGround(ServerLevel level, BlockPos pos, RandomSource random) {
        if (!level.getBlockState(pos).is(FireBlocks.block(FireBlocks.Shape.GROUND, false)) ||
                random.nextDouble() >= FireConfig.RECOVERY_CHANCE.get()) return;
        if (level.getMaxLocalRawBrightness(pos.above()) < 9) return;
        ResourceLocation target = level.getBlockEntity(pos) instanceof GroundMemory memory
                ? memory.recovery() : new ResourceLocation("minecraft", "dirt");
        Block block = ForgeRegistries.BLOCKS.getValue(target);
        if (block == null || block == Blocks.AIR) block = Blocks.DIRT;
        level.setBlock(pos, block.defaultBlockState(), Block.UPDATE_ALL);
    }

    public static void smoke(Level level, BlockPos pos, RandomSource random) {
        if (random.nextInt(3) == 0) {
            level.addParticle(ParticleTypes.SMOKE, pos.getX() + random.nextDouble(), pos.getY() + 0.8,
                    pos.getZ() + random.nextDouble(), 0, 0.025, 0);
        }
        if (random.nextInt(8) == 0) {
            level.addParticle(ParticleTypes.SMALL_FLAME, pos.getX() + random.nextDouble(), pos.getY() + 0.75,
                    pos.getZ() + random.nextDouble(), 0, 0.01, 0);
        }
    }

    private static Optional<FireBlocks.Shape> shape(BlockState state, ServerLevel level, BlockPos pos) {
        Block block = state.getBlock();
        if (state.is(GROUND) || block == Blocks.GRASS_BLOCK || block instanceof GrassBlock) {
            return Optional.of(FireBlocks.Shape.GROUND);
        }
        if (state.is(PLANTS) && block instanceof BushBlock) return Optional.of(FireBlocks.Shape.PLANT);
        if (state.getFlammability(level, pos, Direction.UP) <= 0 &&
                state.getFlammability(level, pos, Direction.NORTH) <= 0 &&
                !state.is(BlockTags.WOODEN_DOORS) && !state.is(BlockTags.WOODEN_TRAPDOORS)) return Optional.empty();
        if (block instanceof StairBlock) return Optional.of(FireBlocks.Shape.STAIRS);
        if (block instanceof SlabBlock) return Optional.of(FireBlocks.Shape.SLAB);
        if (block instanceof FenceBlock) return Optional.of(FireBlocks.Shape.FENCE);
        if (block instanceof FenceGateBlock) return Optional.of(FireBlocks.Shape.FENCE_GATE);
        if (block instanceof DoorBlock) return Optional.of(FireBlocks.Shape.DOOR);
        if (block instanceof TrapDoorBlock) return Optional.of(FireBlocks.Shape.TRAPDOOR);
        if (block instanceof BushBlock) return Optional.of(FireBlocks.Shape.PLANT);
        if (block instanceof LeavesBlock || state.is(BlockTags.LEAVES)) return Optional.of(FireBlocks.Shape.LEAVES);
        if (state.isCollisionShapeFullBlock(level, pos)) return Optional.of(FireBlocks.Shape.SOLID);
        return Optional.empty();
    }

    private static ResourceLocation recoveryTarget(BlockState source) {
        ResourceLocation id = ForgeRegistries.BLOCKS.getKey(source.getBlock());
        if (id != null && id.getPath().endsWith("_grassy_regolith")) {
            ResourceLocation bare = new ResourceLocation(id.getNamespace(),
                    id.getPath().replace("_grassy_regolith", "_regolith"));
            if (ForgeRegistries.BLOCKS.containsKey(bare)) return bare;
        }
        return new ResourceLocation("minecraft", "dirt");
    }

    private static double chance(ServerLevel level, BlockPos pos) {
        var biome = level.getBiome(pos).value();
        double climate = 1.0 + Math.max(-0.35, Math.min(0.35,
                biome.getBaseTemperature() * 0.2 -
                        (biome.getPrecipitationAt(pos) == Biome.Precipitation.NONE ? 0.0 : 0.2)));
        return FireConfig.SPREAD_CHANCE.get() * climate;
    }

    private static boolean playersNear(ServerLevel level, BlockPos pos) {
        int radius = FireConfig.PLAYER_RADIUS.get();
        double limit = (double) radius * radius;
        for (ServerPlayer player : level.players()) {
            if (player.distanceToSqr(pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5) <= limit) return true;
        }
        return false;
    }

    private static boolean replaceDoorPair(ServerLevel level, BlockPos pos, BlockState source, boolean smoldering) {
        if (!source.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) return false;
        BlockPos lower = source.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.LOWER
                ? pos : pos.below();
        BlockPos upper = lower.above();
        BlockState lowerState = level.getBlockState(lower);
        BlockState upperState = level.getBlockState(upper);
        if (lowerState.getBlock() != upperState.getBlock() ||
                !level.hasChunkAt(lower) || !level.hasChunkAt(upper)) return false;
        Block target = FireBlocks.block(FireBlocks.Shape.DOOR, smoldering);
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        level.setBlock(upper, copySharedProperties(upperState, target.defaultBlockState()), flags);
        level.setBlock(lower, copySharedProperties(lowerState, target.defaultBlockState()), flags);
        if (smoldering) {
            level.scheduleTick(lower, target, FireConfig.SMOLDER_TICKS.get());
            level.scheduleTick(upper, target, FireConfig.SMOLDER_TICKS.get());
        }
        return true;
    }

    private static boolean exhausted(ServerLevel level) {
        return IGNITIONS.getOrDefault(level, 0) >= FireConfig.MAX_IGNITIONS_PER_TICK.get();
    }

    private static void spend(ServerLevel level) { IGNITIONS.merge(level, 1, Integer::sum); }

    @SuppressWarnings({"rawtypes", "unchecked"})
    private static BlockState copySharedProperties(BlockState source, BlockState target) {
        for (Property property : source.getProperties()) {
            Property matching = target.getBlock().getStateDefinition().getProperty(property.getName());
            if (matching != null && matching.getValue(property.getName(source.getValue(property))).isPresent()) {
                target = target.setValue(matching, source.getValue(property));
            }
        }
        return target;
    }

    private FireEvents() {}
}
