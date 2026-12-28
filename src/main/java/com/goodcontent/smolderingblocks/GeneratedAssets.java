package com.goodcontent.smolderingblocks;

import java.awt.image.BufferedImage;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.TreeSet;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.imageio.ImageIO;
import com.google.gson.JsonParser;
import net.minecraft.client.renderer.ItemBlockRenderTypes;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.network.chat.Component;
import net.minecraft.server.packs.PackType;
import net.minecraft.server.packs.PathPackResources;
import net.minecraft.server.packs.repository.Pack;
import net.minecraft.server.packs.repository.PackSource;
import net.minecraftforge.event.AddPackFindersEvent;
import net.minecraftforge.fml.loading.FMLPaths;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;

/** Creates the shape models and char palette used by every discovered burnable source. */
public final class GeneratedAssets {
    private static final Pattern MODEL_ID = Pattern.compile("minecraft:block/(oak_[a-z_]+)");

    public static void registerRenderLayers(FMLClientSetupEvent event) {
        event.enqueueWork(() -> {
            for (FireBlocks.Shape shape : new FireBlocks.Shape[] {
                    FireBlocks.Shape.LEAVES, FireBlocks.Shape.PLANT, FireBlocks.Shape.DOOR, FireBlocks.Shape.TRAPDOOR }) {
                ItemBlockRenderTypes.setRenderLayer(FireBlocks.block(shape, true), RenderType.cutout());
                ItemBlockRenderTypes.setRenderLayer(FireBlocks.block(shape, false), RenderType.cutout());
            }
        });
    }
    public static void registerPack(AddPackFindersEvent event) {
        if (event.getPackType() != PackType.CLIENT_RESOURCES) return;
        boolean visualFixture = Boolean.getBoolean("smoldering_blocks.visualHarness");
        Path root = FMLPaths.GAMEDIR.get().resolve("cache/smoldering-and-charred-blocks")
                .resolve(generatedDirectory(visualFixture));
        try {
            generate(root, visualFixture);
        } catch (IOException exception) {
            throw new IllegalStateException("Unable to build Smoldering & Charred Blocks resources", exception);
        }
        event.addRepositorySource(output -> {
            Pack pack = Pack.readMetaAndCreate("smoldering_blocks:generated",
                    Component.literal("Generated burnt block models"), true,
                    id -> new PathPackResources(id, root, false),
                    PackType.CLIENT_RESOURCES, Pack.Position.TOP, PackSource.BUILT_IN);
            if (pack == null) throw new IllegalStateException("Generated fire pack metadata is invalid");
            output.accept(pack);
        });
    }

    static String generatedDirectory(boolean visualFixture) {
        // Do not adopt the legacy shared directory, which may already contain fixture overrides.
        return visualFixture ? "generated-visual-fixture-assets" : "generated-runtime-assets";
    }

    static void generate(Path root) throws IOException { generate(root, Boolean.getBoolean("smoldering_blocks.visualHarness")); }

    private static void generate(Path root, boolean visualFixture) throws IOException {
        write(root.resolve("pack.mcmeta"), "{\"pack\":{\"pack_format\":15,\"description\":\"Generated burnt block models\"}}");
        Path assets = root.resolve("assets/smoldering_blocks");
        for (FireBlocks.Shape shape : FireBlocks.Shape.values()) {
            String name = shape.name().toLowerCase(Locale.ROOT);
            for (boolean smoldering : new boolean[] {true, false}) {
                String id = (smoldering ? "smoldering_" : "burnt_") + name;
                texture(assets.resolve("textures/block/" + id + ".png"), shape, smoldering);
                model(assets, id, shape);
                blockstate(assets, id, shape);
                String itemParent = switch (shape) {
                    case FENCE -> id + "_inventory";
                    case TRAPDOOR -> id + "_bottom";
                    case DOOR -> null;
                    default -> id;
                };
                write(assets.resolve("models/item/" + id + ".json"), itemParent == null
                        ? "{\"parent\":\"minecraft:item/generated\",\"textures\":{\"layer0\":\"smoldering_blocks:block/" + id + "\"}}"
                        : "{\"parent\":\"smoldering_blocks:block/" + itemParent + "\"}");
            }
        }
        write(assets.resolve("lang/en_us.json"), "{\"block.smoldering_blocks.burnt_ground\":\"Burnt Ground\","
                + "\"block.smoldering_blocks.smoldering_ground\":\"Smoldering Ground\","
                + "\"block.smoldering_blocks.source_remnant\":\"Charred Remnant\"}");
        if (visualFixture) {
            Path fixture = root.resolve("assets/fire_fixture");
            write(fixture.resolve("blockstates/violet_wood.json"),
                    "{\"variants\":{\"\":{\"model\":\"fire_fixture:block/violet_wood\"}}}");
            write(fixture.resolve("models/block/violet_wood.json"),
                    "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"minecraft:block/crimson_planks\"}}");
        }
    }

    private static void model(Path assets, String id, FireBlocks.Shape shape) throws IOException {
        String texture = "smoldering_blocks:block/" + id;
        if (shape == FireBlocks.Shape.GROUND || shape == FireBlocks.Shape.SOLID || shape == FireBlocks.Shape.LEAVES) {
            write(assets.resolve("models/block/" + id + ".json"),
                    "{\"parent\":\"minecraft:block/cube_all\",\"textures\":{\"all\":\"" + texture + "\"}}");
            return;
        }
        if (shape == FireBlocks.Shape.PLANT) {
            write(assets.resolve("models/block/" + id + ".json"),
                    "{\"parent\":\"minecraft:block/cross\",\"textures\":{\"cross\":\"" + texture + "\"}}");
            return;
        }
        String template = template(shape);
        Set<String> sourceModels = new TreeSet<>();
        Matcher matcher = MODEL_ID.matcher(vanilla("blockstates/" + template + ".json"));
        while (matcher.find()) sourceModels.add(matcher.group(1));
        if (shape == FireBlocks.Shape.FENCE) sourceModels.add("oak_fence_inventory");
        for (String sourceModel : sourceModels) {
            String targetModel = sourceModel.equals("oak_planks") ? id + "_double"
                    : id + sourceModel.substring(template.length());
            var json = JsonParser.parseString(vanilla("models/block/" + sourceModel + ".json")).getAsJsonObject();
            if (json.has("textures")) {
                var textures = json.getAsJsonObject("textures");
                for (String key : textures.keySet()) textures.addProperty(key, texture);
            }
            write(assets.resolve("models/block/" + targetModel + ".json"), json.toString());
        }
    }

    private static void blockstate(Path assets, String id, FireBlocks.Shape shape) throws IOException {
        String json;
        if (shape != FireBlocks.Shape.GROUND && shape != FireBlocks.Shape.SOLID) {
            String template = template(shape);
            json = vanilla("blockstates/" + template + ".json")
                    .replace("minecraft:block/oak_planks", "smoldering_blocks:block/" + id + "_double")
                    .replace("minecraft:block/" + template, "smoldering_blocks:block/" + id);
        } else {
            json = "{\"variants\":{\"\":{\"model\":\"smoldering_blocks:block/" + id + "\"}}}";
        }
        write(assets.resolve("blockstates/" + id + ".json"), json);
    }

    private static String template(FireBlocks.Shape shape) {
        return switch (shape) {
            case LEAVES -> "oak_leaves";
            case SLAB -> "oak_slab";
            case STAIRS -> "oak_stairs";
            case FENCE -> "oak_fence";
            case FENCE_GATE -> "oak_fence_gate";
            case DOOR -> "oak_door";
            case TRAPDOOR -> "oak_trapdoor";
            case PLANT -> "poppy";
            default -> throw new IllegalArgumentException("No vanilla template for " + shape);
        };
    }

    private static String vanilla(String path) throws IOException {
        try (var input = GeneratedAssets.class.getClassLoader().getResourceAsStream("assets/minecraft/" + path)) {
            if (input == null) throw new IOException("Missing vanilla template " + path);
            return new String(input.readAllBytes(), StandardCharsets.UTF_8);
        }
    }

    private static void texture(Path path, FireBlocks.Shape shape, boolean smoldering) throws IOException {
        Files.createDirectories(path.getParent());
        BufferedImage image = new BufferedImage(16, 16, BufferedImage.TYPE_INT_ARGB);
        String sourceName = switch (shape) {
            case GROUND -> "dirt";
            case LEAVES -> "oak_leaves";
            case PLANT -> "poppy";
            default -> "oak_planks";
        };
        BufferedImage source;
        try (var input = GeneratedAssets.class.getClassLoader().getResourceAsStream(
                "assets/minecraft/textures/block/" + sourceName + ".png")) {
            if (input == null || (source = ImageIO.read(input)) == null) {
                throw new IOException("Missing vanilla texture " + sourceName);
            }
        }
        Random random = new Random(0xBCF1E5L + shape.ordinal() * 97L + (smoldering ? 1 : 0));
        for (int y = 0; y < 16; y++) {
            for (int x = 0; x < 16; x++) {
                int pixel = source.getRGB(x, y);
                int alpha = pixel >>> 24;
                int brightness = (((pixel >> 16) & 255) + ((pixel >> 8) & 255) + (pixel & 255)) / 3;
                int crack = random.nextInt(9);
                boolean ember = smoldering && random.nextInt(27) == 0;
                int red = ember ? 192 : 22 + brightness / 3 + crack;
                int green = ember ? 66 : 19 + brightness / 5 + crack / 2;
                int blue = ember ? 18 : 18 + brightness / 7 + crack / 3;
                image.setRGB(x, y, (alpha << 24) | (red << 16) | (green << 8) | blue);
            }
        }
        if (!ImageIO.write(image, "png", path.toFile())) throw new IOException("PNG writer unavailable");
    }

    private static void write(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content + "\n", StandardCharsets.UTF_8);
    }

    private GeneratedAssets() {}
}
