package com.bettercontent.betterwildfire;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.LightningBolt;
import net.minecraft.world.entity.projectile.AbstractArrow;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraftforge.event.entity.EntityJoinLevelEvent;
import net.minecraftforge.event.entity.ProjectileImpactEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.registries.ForgeRegistries;

public final class FireEvents {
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

    /** Explicit ignition shares the same source-state remnant API as vanilla consumption. */
    public static boolean tryIgnite(ServerLevel level, BlockPos pos) {
        return CharredRemnants.tryChar(level, pos);
    }

    // Legacy registered palette blocks remain readable in existing saves. These
    // callbacks never create new palette conversions or perform additional spread.
    public static void advance(ServerLevel level, BlockPos pos, FireBlocks.Shape shape, RandomSource random) {
        BlockState source = level.getBlockState(pos);
        if (!source.is(FireBlocks.block(shape, true))) return;
        ResourceLocation recovery = shape == FireBlocks.Shape.GROUND && level.getBlockEntity(pos) instanceof GroundMemory memory
                ? memory.recovery() : new ResourceLocation("minecraft", "dirt");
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
    }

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
