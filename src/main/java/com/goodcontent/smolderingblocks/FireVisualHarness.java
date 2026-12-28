package com.goodcontent.smolderingblocks;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

/** An isolated client scene driver. Enabled only in the runVisualHarness Gradle profile. */
@Mod.EventBusSubscriber(modid = BetterContentFire.ID, value = Dist.CLIENT)
public final class FireVisualHarness {
    private static final String[] CAPTURES = {
            "01-meadow-active.png", "02-meadow-smoldering.png", "03-forest-fire.png",
            "04-wooden-structure.png", "05-charred-structure.png", "06-rain-extinguish.png",
            "07-ground-recovery.png", "08-dusk-fire.png", "09-dynamic-tree-before.png",
            "10-dynamic-tree-fall.png", "11-dynamic-tree-after.png"
    };
    private static final BlockPos ORIGIN = new BlockPos(0, 220, 0);
    private static int menuTicks;
    private static int sceneTicks;
    private static int scene;
    private static int warmupTicks;
    private static boolean creating;
    private static boolean prepared;
    private static boolean capturePending, failed;
    private static int attemptTicks, sceneDeadline, captureDeadline;
    private static volatile int preparedScene = -1;
    private static volatile Throwable sceneFailure;

    private static void fail(Minecraft minecraft, String reason) {
        if (failed) return;
        failed = true;
        System.err.println("FIRE_VISUAL_HARNESS failed scene=" + scene + " " + reason);
        minecraft.stop();
    }

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("smoldering_blocks.visualHarness")) return;
        Minecraft minecraft = Minecraft.getInstance();
        if (failed) return;
        if (++attemptTicks >= 20 * 60 * 12) { fail(minecraft, "attempt deadline"); return; }
        if (!creating) {
            if (minecraft.screen != null && ++menuTicks > 40) {
                creating = true;
                String name = "fire-review-" + System.currentTimeMillis();
                minecraft.createWorldOpenFlows().createFreshLevel(name,
                        new LevelSettings("Fire visual review", GameType.CREATIVE, false, Difficulty.PEACEFUL,
                                true, new GameRules(), WorldDataConfiguration.DEFAULT),
                        new WorldOptions(0xBCF1E5L, false, false), WorldPresets::createNormalWorldDimensions);
            }
            return;
        }
        if (minecraft.level == null || minecraft.player == null || minecraft.getSingleplayerServer() == null) return;
        minecraft.options.hideGui = true;
        if (++warmupTicks < 120) return;
        if (scene >= CAPTURES.length) {
            if (++sceneTicks > 30) minecraft.stop();
            return;
        }
        if (sceneFailure != null) { fail(minecraft, "scene preparation: " + sceneFailure); return; }
        if (!prepared) {
            prepared = true;
            int current = scene;
            sceneDeadline = attemptTicks + 1200;
            var server = minecraft.getSingleplayerServer();
            server.execute(() -> {
                try { prepareScene(server.overworld(), current); }
                catch (RuntimeException | LinkageError failure) { sceneFailure = failure; }
            });
            sceneTicks = 0;
        }
        if (attemptTicks >= sceneDeadline || capturePending && attemptTicks >= captureDeadline) {
            fail(minecraft, "scene/screenshot deadline"); return;
        }
        if (preparedScene != scene) return;
        if (!capturePending && ++sceneTicks >= (scene == 9 ? 5 : 35)) {
            capturePending = true;
            int requested = scene;
            captureDeadline = attemptTicks + 240;
            String name = CAPTURES[requested];
            try {
                Screenshot.grab(minecraft.gameDirectory, name, minecraft.getMainRenderTarget(), message -> minecraft.execute(() -> {
                    if (failed || !capturePending || requested != scene) return;
                    Path root = minecraft.gameDirectory.toPath();
                    Path file = root.resolve("screenshots").resolve(name);
                    if (attemptTicks >= captureDeadline || !Files.isRegularFile(file, java.nio.file.LinkOption.NOFOLLOW_LINKS)) {
                        fail(minecraft, "missing or late screenshot " + name); return;
                    }
                    System.out.println("FIRE_VISUAL_HARNESS captured " + name);
                    scene++;
                    prepared = false;
                    capturePending = false;
                    sceneTicks = 0;
                    if (scene == CAPTURES.length) {
                        try {
                            Files.write(root.resolve("fire-visual-complete.txt"), List.of(CAPTURES),
                                    java.nio.file.StandardOpenOption.CREATE_NEW);
                        } catch (java.io.IOException failure) { fail(minecraft, "completion: " + failure); }
                    }
                }));
            } catch (RuntimeException failure) { fail(minecraft, "capture: " + failure); }
        }
    }

    private static void prepareScene(ServerLevel level, int index) {
        FireConfig.SPREAD_CHANCE.set(0.005);
        level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, level.getServer());
        level.setDayTime(index == 7 ? 13000 : 6000);
        level.setWeatherParameters(0, 0, false, false);
        for (int x = -15; x <= 15; x++) {
            for (int z = -15; z <= 15; z++) {
                for (int y = 0; y <= 9; y++) {
                    level.setBlock(ORIGIN.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
                }
                level.setBlock(ORIGIN.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                level.setBlock(ORIGIN.offset(x, 0, z), Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
        }
        var player = level.getServer().getPlayerList().getPlayers().stream().findFirst().orElse(null);
        if (player != null) {
            player.teleportTo(level, 0.5, 224.5, 10.5, 180, 22);
            player.setNoGravity(true);
        }
        switch (index) {
            case 0 -> {
                fire(level, 0, 0);
                scorchGround(level, -2, 0, false);
                scorchGround(level, 2, 1, true);
                scorchGround(level, -1, -2, true);
            }
            case 1 -> {
                fire(level, -2, 0);
                for (int x = -5; x <= 5; x++) for (int z = -4; z <= 4; z++) {
                    if ((x + z) % 3 == 0) scorchGround(level, x, z, (x & 1) == 0);
                }
            }
            case 2 -> {
                tree(level, -3, -2); tree(level, 3, -3);
                fire(level, 0, -1);
                fire(level, -1, -2);
                fire(level, 2, -3);
                scorch(level, -3, ORIGIN.getY() + 2, -2);
                scorch(level, 3, ORIGIN.getY() + 4, -3);
                scorchGround(level, 0, 0, true);
            }
            case 3 -> {
                structure(level, false);
                fire(level, 0, 2);
                fire(level, -2, 2);
                fire(level, 2, 2);
                scorch(level, -2, ORIGIN.getY() + 1, -4);
                scorch(level, 2, ORIGIN.getY() + 1, -4);
            }
            case 4 -> structure(level, true);
            case 5 -> {
                for (int x = -4; x <= 4; x++) scorchGround(level, x, 0, x % 2 == 0);
            }
            case 6 -> {
                for (int x = -6; x <= 6; x++) for (int z = -4; z <= 4; z++) {
                    if ((x + z) % 4 == 0) scorchGround(level, x, z, false);
                    else if ((x - z) % 4 == 0) level.setBlock(ORIGIN.offset(x, 0, z),
                            Blocks.DIRT.defaultBlockState(), Block.UPDATE_ALL);
                }
            }
            case 7 -> {
                tree(level, -3, -3); structure(level, false);
                fire(level, 0, 2); fire(level, 3, -1);
                for (int x = -4; x <= 4; x += 2) scorchGround(level, x, 1, true);
            }
            case 8 -> {
                DynamicTreeVisualScene.grow(level, ORIGIN.offset(0, 0, -2));
                fire(level, 3, -2);
            }
            case 9 -> {
                BlockPos root = ORIGIN.offset(0, 0, -2);
                DynamicTreeVisualScene.grow(level, root);
                fire(level, 3, -2);
                DynamicTreeVisualScene.burn(level, root);
            }
            case 10 -> {
                for (int x = -4; x <= 4; x++) scorchGround(level, x, -2, false);
                level.setBlock(ORIGIN.offset(0, 1, -2), Blocks.OAK_SAPLING.defaultBlockState(), Block.UPDATE_ALL);
            }
            default -> throw new IllegalArgumentException("Unknown scene " + index);
        }
        if (index == 5) level.setWeatherParameters(0, 500, true, false);
        preparedScene = index;
    }

    private static void fire(ServerLevel level, int x, int z) {
        level.setBlock(ORIGIN.offset(x, 0, z), Blocks.NETHERRACK.defaultBlockState(), Block.UPDATE_ALL);
        level.setBlock(ORIGIN.offset(x, 1, z), Blocks.FIRE.defaultBlockState(), Block.UPDATE_ALL);
    }

    private static void scorchGround(ServerLevel level, int x, int z, boolean smoldering) {
        BlockPos pos = ORIGIN.offset(x, 0, z);
        if (!FireEvents.tryIgnite(level, pos)) throw new IllegalStateException("Unable to char scene ground: " + pos);
        if (!smoldering && !RemnantBlock.finishSmoldering(level, pos, level.getBlockState(pos)))
            throw new IllegalStateException("Unable to cool scene remnant: " + pos);
    }

    private static void scorch(ServerLevel level, int x, int y, int z) {
        FireEvents.tryIgnite(level, new BlockPos(x, y, z));
    }

    private static void tree(ServerLevel level, int x, int z) {
        for (int y = 1; y <= 6; y++) level.setBlock(ORIGIN.offset(x, y, z),
                Blocks.OAK_LOG.defaultBlockState(), Block.UPDATE_ALL);
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) for (int dy = 5; dy <= 7; dy++) {
            if ((dx != 0 || dz != 0 || dy > 6) && Math.abs(dx) + Math.abs(dz) + Math.abs(dy - 6) < 5) {
                level.setBlock(ORIGIN.offset(x + dx, dy, z + dz), Blocks.OAK_LEAVES.defaultBlockState(), Block.UPDATE_ALL);
            }
        }
    }

    private static void structure(ServerLevel level, boolean burnt) {
        Block wall = burnt ? FireBlocks.block(FireBlocks.Shape.SOLID, false) : Blocks.OAK_PLANKS;
        Block fixture = burnt ? wall : ForgeRegistries.BLOCKS.getValue(new ResourceLocation("fire_fixture", "violet_wood"));
        if (fixture == null) fixture = wall;
        Block stair = burnt ? FireBlocks.block(FireBlocks.Shape.STAIRS, false) : Blocks.OAK_STAIRS;
        Block slab = burnt ? FireBlocks.block(FireBlocks.Shape.SLAB, false) : Blocks.OAK_SLAB;
        for (int x = -5; x <= 5; x++) for (int y = 1; y <= 3; y++) {
            level.setBlock(ORIGIN.offset(x, y, -4), (x > 0 ? fixture : wall).defaultBlockState(), Block.UPDATE_ALL);
        }
        for (int x = -5; x <= 5; x++) {
            level.setBlock(ORIGIN.offset(x, 4, -4), slab.defaultBlockState(), Block.UPDATE_ALL);
            level.setBlock(ORIGIN.offset(x, 1, -1), stair.defaultBlockState(), Block.UPDATE_ALL);
        }
    }

    private FireVisualHarness() {}
}
