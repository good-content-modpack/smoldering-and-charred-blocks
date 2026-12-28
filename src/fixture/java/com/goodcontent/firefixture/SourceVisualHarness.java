package com.goodcontent.firefixture;

import com.goodcontent.smolderingblocks.*;
import com.mojang.logging.LogUtils;
import org.slf4j.Logger;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.block.model.BakedQuad;
import net.minecraft.client.resources.model.BakedModel;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.RandomSource;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.entity.SignBlockEntity;
import net.minecraft.world.level.block.entity.SignText;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.client.model.data.ModelData;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.registries.ForgeRegistries;

/** Nonshipping, programmatic native renderer probe. No mouse/key or GUI acceptance claims. */
@Mod.EventBusSubscriber(modid = "fire_fixture", value = Dist.CLIENT)
public final class SourceVisualHarness {
    private record Sample(String name, BlockState source, BlockPos original, BlockPos remnant) {}
    private static final BlockPos ORIGIN = new BlockPos(0, 220, 0);
    private static final String MARKER = "WILDFIRE_SOURCE_VISUAL";
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final long DEADLINE_NANOS = 12L * 60 * 1_000_000_000;
    private static volatile List<Sample> samples;
    private static volatile Throwable serverFailure;
    private static long started;
    private static int ticks;
    private static int phase;
    private static boolean creating;
    private static boolean preparing, ignitionRequested;
    private static volatile boolean ignitionComplete;
    private static boolean capturePending;
    private static boolean finished;
    private static BakedModel beforeReloadModel;
    private static CompletableFuture<Void> reload;

    @SubscribeEvent
    public static void clientTick(TickEvent.ClientTickEvent event) {
        if (event.phase != TickEvent.Phase.END || !Boolean.getBoolean("smoldering_blocks.sourceVisualHarness") || finished) return;
        Minecraft mc = Minecraft.getInstance();
        try {
            if (started == 0) started = System.nanoTime();
            require(System.nanoTime() - started < DEADLINE_NANOS, "12-minute total probe deadline");
            if (serverFailure != null) throw new IllegalStateException("Server scene preparation failed", serverFailure);
            if (!creating) {
                if (mc.screen != null && ++ticks > 40) {
                    creating = true;
                    ticks = 0;
                    mc.createWorldOpenFlows().createFreshLevel("source-fire-probe-" + System.currentTimeMillis(),
                            new LevelSettings("Source / charred native probe", GameType.CREATIVE, false,
                                    Difficulty.PEACEFUL, true, new GameRules(), WorldDataConfiguration.DEFAULT),
                            new WorldOptions(0xBC5012CEL, false, false), WorldPresets::createNormalWorldDimensions);
                }
                return;
            }
            if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) return;
            mc.options.hideGui = true;
            if (!preparing) {
                if (++ticks < 100) return;
                preparing = true;
                ticks = 0;
                mc.getSingleplayerServer().execute(() -> {
                    try { prepare(mc.getSingleplayerServer().overworld()); }
                    catch (Throwable error) { serverFailure = error; }
                });
            }
            if (samples == null || capturePending) return;
            if (phase == 0) {
                if (!ignitionRequested) {
                    if (samples.stream().anyMatch(sample -> !mc.level.hasChunkAt(sample.remnant)
                            || !mc.level.hasChunkAt(sample.original) || mc.level.getBlockState(sample.remnant) != sample.source
                            || mc.level.getBlockState(sample.original) != sample.source)) return;
                    ignitionRequested = true;
                    var server = mc.getSingleplayerServer();
                    server.execute(() -> {
                        try { ignite(server.overworld()); }
                        catch (RuntimeException | LinkageError failure) { serverFailure = failure; }
                    });
                    return;
                }
                if (!ignitionComplete) return;
                for (Sample sample : samples) {
                    if (!mc.level.hasChunkAt(sample.remnant)) continue;
                    var state = mc.level.getBlockState(sample.remnant);
                    if (state.getBlock() instanceof RemnantBlock && !state.getValue(RemnantBlock.SMOLDERING))
                        throw new IllegalStateException("Remnant cooled before smoldering replication: " + sample.name + " at " + sample.remnant);
                }
                if (!replicated(mc, true)) return;
                probe(mc, true, "smoldering");
                phase = 1;
                ticks = 0;
            } else if (phase == 1) {
                if (!replicated(mc, false)) return;
                if (++ticks < 40) return; // Give chunk rebuilds/frame rendering time after stage completion.
                probe(mc, false, "charred-before-reload");
                beforeReloadModel = model(mc, samples.get(0).remnant);
                capture(mc, "01-source-charred-before-reload.png", () -> {
                    phase = 2;
                    reload = mc.reloadResourcePacks();
                    LOGGER.info(MARKER + " reload-requested");
                });
            } else if (phase == 2 && reload.isDone()) {
                reload.join(); // Exceptional reloads fail the probe, never count as refresh.
                require(model(mc, samples.get(0).remnant) != beforeReloadModel, "reload must replace baked wrapper instance");
                phase = 3;
                ticks = 0;
            } else if (phase == 3 && ++ticks >= 60) {
                probe(mc, false, "charred-after-reload");
                capture(mc, "02-source-charred-after-reload.png", () -> {
                    phase = 4;
                    ticks = 0;
                    LOGGER.info(MARKER + " PASS samples=" + samples.size()
                            + " stages=smoldering,charred reloads=1 screenshots=2 human_acceptance=PENDING");
                });
            } else if (phase == 4 && ++ticks > 30) {
                finished = true;
                mc.stop();
            }
        } catch (Throwable failure) {
            finished = true;
            LOGGER.error(MARKER + " FAIL", failure);
            mc.stop();
        }
    }

    private static void prepare(ServerLevel level) {
        level.getGameRules().getRule(GameRules.RULE_DOFIRETICK).set(false, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_RANDOMTICKING).set(0, level.getServer());
        level.getGameRules().getRule(GameRules.RULE_DAYLIGHT).set(false, level.getServer());
        level.setDayTime(6000);
        level.setWeatherParameters(0, 0, false, false);
        for (int x = -18; x <= 18; x++) for (int z = -13; z <= 13; z++) {
            level.setBlock(ORIGIN.offset(x, -1, z), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
            for (int y = 0; y <= 5; y++) level.setBlock(ORIGIN.offset(x, y, z), Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS);
        }
        List<String> names = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        add(names, states, "grass block", Blocks.GRASS_BLOCK.defaultBlockState());
        add(names, states, "short grass", Blocks.GRASS.defaultBlockState());
        add(names, states, "tall grass LOWER", Blocks.TALL_GRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        add(names, states, "tall grass UPPER", Blocks.TALL_GRASS.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        add(names, states, "dandelion", Blocks.DANDELION.defaultBlockState());
        add(names, states, "poppy", Blocks.POPPY.defaultBlockState());
        add(names, states, "oak log X", Blocks.OAK_LOG.defaultBlockState().setValue(BlockStateProperties.AXIS, Direction.Axis.X));
        add(names, states, "birch log Y", Blocks.BIRCH_LOG.defaultBlockState());
        add(names, states, "oak stairs TOP", Blocks.OAK_STAIRS.defaultBlockState().setValue(BlockStateProperties.HALF, Half.TOP));
        add(names, states, "oak door LOWER", Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER));
        add(names, states, "oak door UPPER", Blocks.OAK_DOOR.defaultBlockState().setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        add(names, states, "trapdoor OPEN", Blocks.OAK_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true));
        add(names, states, "oak slab TOP", Blocks.OAK_SLAB.defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
        add(names, states, "oak fence E/W", Blocks.OAK_FENCE.defaultBlockState().setValue(BlockStateProperties.EAST, true).setValue(BlockStateProperties.WEST, true));
        add(names, states, "oak leaves", Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true));
        Block violet = ForgeRegistries.BLOCKS.getValue(new ResourceLocation("fire_fixture", "violet_wood"));
        require(violet != null && violet != Blocks.AIR, "declared fixture violet wood is registered");
        add(names, states, "modded violet wood", violet.defaultBlockState());
        List<Sample> built = new ArrayList<>();
        for (int i = 0; i < states.size(); i++) {
            int x = (i % 4) * 8 - 13;
            int z = (i / 4) * 6 - 10;
            BlockPos original = ORIGIN.offset(x, 1, z);
            BlockPos remnant = original.east(3);
            BlockState source = states.get(i);
            for (BlockPos pos : List.of(original, remnant)) placeSource(level, pos, source);
            built.add(new Sample(names.get(i), source, original, remnant));
            label(level, original.south(1), names.get(i), "SOURCE");
            label(level, remnant.south(1), names.get(i), "CHARRED");
        }
        label(level, ORIGIN.offset(-1, 1, 13), "SOURCE / CHARRED", "PAIRED HALVES");
        var player = level.getServer().getPlayerList().getPlayers().stream().findFirst().orElseThrow();
        player.teleportTo(level, 0.5, 240, 29, 180, 38);
        player.setNoGravity(true);
        samples = List.copyOf(built);
        LOGGER.info(MARKER + " scene-ready samples=" + built.size() + " paired_halves=true seed=BC5012CE");
    }

    private static void placeSource(ServerLevel level, BlockPos pos, BlockState source) {
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE;
        if (source.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) {
            boolean upper = source.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER;
            BlockPos lower = upper ? pos.below() : pos;
            level.setBlock(lower.below(), Blocks.GRASS_BLOCK.defaultBlockState(), flags);
            level.setBlock(lower, source.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.LOWER), flags);
            level.setBlock(lower.above(), source.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER), flags);
        } else {
            level.setBlock(pos.below(), Blocks.GRASS_BLOCK.defaultBlockState(), flags);
            level.setBlock(pos, source, flags);
        }
    }

    private static void ignite(ServerLevel level) {
        for (Sample sample : samples) require(level.hasChunkAt(sample.remnant) && level.getBlockState(sample.remnant) == sample.source,
                "acknowledged source changed: " + sample.name + " at " + sample.remnant);
        int previous = FireConfig.SMOLDER_TICKS.get();
        FireConfig.SMOLDER_TICKS.set(240); // Fresh fixture only; production block callbacks finish the phase.
        try {
            for (Sample sample : samples) require(FireEvents.tryIgnite(level, sample.remnant), "fixture source admitted: " + sample.name);
            ignitionComplete = true;
        } finally { FireConfig.SMOLDER_TICKS.set(previous); }
    }

    private static void add(List<String> names, List<BlockState> states, String name, BlockState state) {
        names.add(name);
        states.add(state);
    }

    private static void label(ServerLevel level, BlockPos pos, String name, String stage) {
        level.setBlock(pos.below(), Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
        level.setBlock(pos, Blocks.OAK_SIGN.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        if (level.getBlockEntity(pos) instanceof SignBlockEntity sign) {
            SignText text = new SignText().setMessage(0, Component.literal(stage))
                    .setMessage(1, Component.literal(name)).setHasGlowingText(true);
            sign.setText(text, true);
            sign.setText(text, false);
            level.sendBlockUpdated(pos, sign.getBlockState(), sign.getBlockState(), Block.UPDATE_CLIENTS);
        }
    }

    private static boolean replicated(Minecraft mc, boolean smoldering) {
        for (Sample sample : samples) {
            if (!(mc.level.getBlockEntity(sample.remnant) instanceof RemnantMemory memory)
                    || !memory.source().equals(sample.source)) return false;
            BlockState state = mc.level.getBlockState(sample.remnant);
            if (!(state.getBlock() instanceof RemnantBlock) || state.getValue(RemnantBlock.SMOLDERING) != smoldering) return false;
        }
        return true;
    }

    private static BakedModel model(Minecraft mc, BlockPos pos) {
        return mc.getBlockRenderer().getBlockModel(mc.level.getBlockState(pos));
    }

    private static void probe(Minecraft mc, boolean smoldering, String round) {
        require(Blocks.FIRE.defaultBlockState().getRenderShape() == net.minecraft.world.level.block.RenderShape.INVISIBLE,
                "native client FIRE presentation mixin active");
        require(Blocks.SOUL_FIRE.defaultBlockState().getRenderShape() == net.minecraft.world.level.block.RenderShape.MODEL,
                "native client SOUL_FIRE presentation unchanged");
        int count = 0;
        for (Sample sample : samples) {
            require(mc.level.getBlockState(sample.original).equals(sample.source), "source preserved: " + sample.name);
            RemnantMemory memory = (RemnantMemory) mc.level.getBlockEntity(sample.remnant);
            require(memory != null && memory.source().equals(sample.source), "stored exact source state: " + sample.name);
            BlockState state = mc.level.getBlockState(sample.remnant);
            require(state.getValue(RemnantBlock.SMOLDERING) == smoldering, "expected stage: " + sample.name);
            BakedModel wrapper = model(mc, sample.remnant);
            require(wrapper instanceof CharredModel, "actual registered model wrapper: " + sample.name);
            ModelData data = wrapper.getModelData(mc.level, sample.remnant, state, memory.getModelData());
            require(sample.source.equals(data.get(RemnantMemory.SOURCE)), "effective model data source: " + sample.name);
            BakedModel original = mc.getBlockRenderer().getBlockModel(sample.source);
            Vec3 offset = sample.source.getOffset(mc.level, sample.remnant);
            long seed = sample.source.getSeed(sample.remnant);
            int sampleQuads = 0;
            var sourceTypes = original.getRenderTypes(sample.source, RandomSource.create(seed), ModelData.EMPTY);
            var remnantTypes = wrapper.getRenderTypes(state, RandomSource.create(seed), data);
            require(sourceTypes.asList().equals(remnantTypes.asList()), "source-seeded render layers: " + sample.name);
            for (RenderType type : sourceTypes) {
                for (int face = -1; face < Direction.values().length; face++) {
                    Direction side = face < 0 ? null : Direction.values()[face];
                    List<BakedQuad> expected = original.getQuads(sample.source, side, RandomSource.create(seed), ModelData.EMPTY, type);
                    List<BakedQuad> actual = wrapper.getQuads(state, side, RandomSource.create(seed), data, type);
                    require(actual.size() == expected.size(), "source quad count: " + sample.name);
                    for (int q = 0; q < expected.size(); q++) {
                        BakedQuad sourceQuad = expected.get(q), charredQuad = actual.get(q);
                        ResourceLocation sourceSprite = sourceQuad.getSprite().contents().name();
                        ResourceLocation actualSprite = charredQuad.getSprite().contents().name();
                        require(!sourceSprite.getPath().equals("missingno") && !actualSprite.getPath().equals("missingno"), "no missing atlas sprite: " + sample.name);
                        require(actualSprite.equals(CharredSpriteSource.spriteId(sourceSprite, smoldering)), "generated sprite identity: " + sample.name + " " + sourceSprite + " -> " + actualSprite);
                        require(charredQuad.getTintIndex() == -1, "no living biome tint: " + sample.name);
                        require(charredQuad.getDirection() == sourceQuad.getDirection(), "source face direction: " + sample.name);
                        int[] a = sourceQuad.getVertices(), b = charredQuad.getVertices();
                        require(a.length == b.length, "vertex stride: " + sample.name);
                        int stride = a.length / 4;
                        for (int vertex = 0; vertex < 4; vertex++) {
                            int base = vertex * stride;
                            double[] delta = {offset.x, offset.y, offset.z};
                            for (int axis = 0; axis < 3; axis++) {
                                double wanted = Float.intBitsToFloat(a[base + axis]) + delta[axis];
                                require(Math.abs(wanted - Float.intBitsToFloat(b[base + axis])) < 0.00001,
                                        "source geometry + native plant offset: " + sample.name);
                            }
                            require(b[base + 3] == -1, "carbonized vertex color: " + sample.name);
                        }
                    }
                    sampleQuads += actual.size();
                }
            }
            require(sampleQuads > 0, "nonempty rendered source geometry: " + sample.name);
            count += sampleQuads;
            LOGGER.info(MARKER + " sample=" + sample.name + " round=" + round + " quads=" + sampleQuads + " source=" + sample.source);
        }
        probeWeightedChoices(mc, smoldering, round);
        LOGGER.info(MARKER + " probe-ok round=" + round + " samples=" + samples.size() + " quads=" + count);
    }

    /** Real weighted fixture baked model, evaluated at deterministic native position seeds. */
    private static void probeWeightedChoices(Minecraft mc, boolean smoldering, String round) {
        Sample sample = samples.stream().filter(s -> s.name.equals("modded violet wood")).findFirst().orElseThrow();
        BlockState state = mc.level.getBlockState(sample.remnant);
        RemnantMemory memory = (RemnantMemory) mc.level.getBlockEntity(sample.remnant);
        require(memory != null, "weighted fixture memory");
        BakedModel wrapper = model(mc, sample.remnant);
        BakedModel original = mc.getBlockRenderer().getBlockModel(sample.source);
        require(original instanceof net.minecraft.client.resources.model.WeightedBakedModel,
                "fixture must actually bake to native WeightedBakedModel");
        Set<ResourceLocation> selected = new HashSet<>();
        for (int i = 0; i < 64; i++) {
            BlockPos seededPos = sample.remnant.offset(i * 13, 0, i * 7);
            long seed = sample.source.getSeed(seededPos);
            ModelData data = wrapper.getModelData(mc.level, seededPos, state, memory.getModelData());
            var sourceTypes = original.getRenderTypes(sample.source, RandomSource.create(seed), ModelData.EMPTY);
            var actualTypes = wrapper.getRenderTypes(state, RandomSource.create(seed), data);
            require(sourceTypes.asList().equals(actualTypes.asList()), "weighted source-seeded render types at " + seededPos);
            int quadCount = 0;
            for (RenderType type : sourceTypes) {
                for (int face = -1; face < Direction.values().length; face++) {
                    Direction side = face < 0 ? null : Direction.values()[face];
                    List<BakedQuad> expected = original.getQuads(sample.source, side, RandomSource.create(seed), ModelData.EMPTY, type);
                    List<BakedQuad> actual = wrapper.getQuads(state, side, RandomSource.create(seed), data, type);
                    require(actual.size() == expected.size(), "weighted source quad count");
                    for (int q = 0; q < expected.size(); q++) {
                        BakedQuad source = expected.get(q), charred = actual.get(q);
                        ResourceLocation sprite = source.getSprite().contents().name();
                        selected.add(sprite);
                        require(charred.getSprite().contents().name().equals(CharredSpriteSource.spriteId(sprite, smoldering)),
                                "weighted native texture selection retained seed=" + seed);
                        require(charred.getTintIndex() == -1, "weighted living tint removed");
                        int[] a = source.getVertices(), b = charred.getVertices();
                        require(a.length == b.length, "weighted source vertex format");
                        for (int vertex = 0; vertex < 4; vertex++) {
                            for (int axis = 0; axis < 3; axis++) {
                                int index = vertex * (a.length / 4) + axis;
                                require(a[index] == b[index], "weighted cube geometry unchanged");
                            }
                        }
                    }
                    quadCount += actual.size();
                }
            }
            require(quadCount > 0, "weighted fixture nonempty for native seed=" + seed);
        }
        require(selected.contains(new ResourceLocation("minecraft", "block/crimson_planks"))
                        && selected.contains(new ResourceLocation("minecraft", "block/oak_planks")),
                "64 native position seeds must exercise BOTH weighted choices: " + selected);
        LOGGER.info(MARKER + " weighted-ok round=" + round + " seeds=64 choices=" + selected.size());
    }

    private static void capture(Minecraft mc, String filename, Runnable after) {
        if (capturePending) return;
        capturePending = true;
        final int scene = phase;
        Screenshot.grab(mc.gameDirectory, filename, mc.getMainRenderTarget(), message -> mc.execute(() -> {
            if (finished || !capturePending || phase != scene || serverFailure != null) return;
            try {
                require(System.nanoTime() - started < DEADLINE_NANOS, "late screenshot callback: " + filename);
                require(Files.isRegularFile(mc.gameDirectory.toPath().resolve("screenshots").resolve(filename)), "native screenshot written: " + filename);
                LOGGER.info(MARKER + " captured=" + filename);
                capturePending = false;
                after.run();
            } catch (Throwable failure) { serverFailure = failure; }
        }));
    }

    private static void require(boolean condition, String message) {
        if (!condition) throw new IllegalStateException(message);
    }

    private SourceVisualHarness() {}
}
