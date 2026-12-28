package com.goodcontent.smolderingblocks;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mojang.blaze3d.platform.NativeImage;
import com.mojang.logging.LogUtils;
import net.minecraft.client.renderer.texture.SpriteContents;
import net.minecraft.client.renderer.texture.SpriteLoader;
import net.minecraft.client.renderer.texture.atlas.SpriteSource;
import net.minecraft.client.renderer.texture.atlas.SpriteSourceType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import net.minecraft.server.packs.resources.Resource;
import net.minecraft.server.packs.resources.ResourceManager;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraftforge.client.textures.ForgeTextureMetadata;
import org.slf4j.Logger;

import java.io.IOException;
import java.io.Reader;
import java.util.LinkedHashSet;
import java.util.Optional;
import java.util.Set;

/** Appended programmatically to the blocks atlas on every reload, after pack sprite sources. */
public final class CharredSpriteSource implements SpriteSource {
    private static final Logger LOGGER = LogUtils.getLogger();

    public static ResourceLocation spriteId(ResourceLocation original, boolean smoldering) {
        return new ResourceLocation("smoldering_blocks", (smoldering ? "smoldering/" : "charred/")
                + original.getNamespace() + "/" + original.getPath());
    }

    @Override
    public void run(ResourceManager manager, Output output) {
        CharredTextureDependencies graph = new CharredTextureDependencies(
                id -> manager.getResource(id).map(resource -> readJson(resource, id)).orElse(null),
                id -> manager.getResourceStack(id).stream().map(resource -> readJson(resource, id))
                        .filter(java.util.Objects::nonNull).toList());
        Set<ResourceLocation> textures = new LinkedHashSet<>();
        var geometryOnly = new java.util.ArrayList<ResourceLocation>();
        for (ResourceLocation id : BuiltInRegistries.BLOCK.keySet().stream().sorted().toList()) {
            var block = BuiltInRegistries.BLOCK.get(id);
            if (block.getStateDefinition().getPossibleStates().stream().anyMatch(CharredRemnants::maySupport))
                textures.addAll(blockTextures(graph, id));
            else if (geometryOnly.size() < AtlasFallbackBudget.MAX_BLOCKS
                    && CharredRemnants.mayHaveStandardModel(block.defaultBlockState())) geometryOnly.add(id);
        }
        var budget = new AtlasFallbackBudget();
        int prior = textures.size();
        for (ResourceLocation block : geometryOnly) {
            if (!budget.hasRoom()) break;
            for (ResourceLocation texture : blockTextures(graph, block).stream().sorted().toList()) {
                if (!budget.hasRoom()) break;
                if (textures.contains(texture)) continue;
                var resource = manager.getResource(TEXTURE_ID_CONVERTER.idToFile(texture));
                if (resource.isEmpty()) continue;
                try (var input = resource.get().open()) {
                    if (budget.admit(input)) textures.add(texture);
                } catch (IOException malformed) {
                    LOGGER.debug("Skipping unreadable fallback charred sprite header {}", texture, malformed);
                }
            }
        }
        LOGGER.debug("Charred atlas considered {} geometry-only blocks, admitted {} additional textures",
                geometryOnly.size(), textures.size() - prior);
        int selected = 0;
        for (ResourceLocation original : textures) {
            // getResource uses the selected highest-priority resource, including its selected metadata.
            Optional<Resource> resource = manager.getResource(TEXTURE_ID_CONVERTER.idToFile(original));
            if (resource.isEmpty()) continue;
            selected++;
            for (boolean smoldering : new boolean[] {false, true}) {
                output.add(spriteId(original, smoldering), () -> load(original, smoldering, resource.get()));
            }
        }
        LOGGER.info("Smoldering & Charred Blocks atlas reload: {} source textures, {} generated charred/smoldering sprites",
                selected, selected * 2);
    }

    private static Set<ResourceLocation> blockTextures(CharredTextureDependencies graph, ResourceLocation id) {
        try { return graph.forBlock(id); }
        catch (RuntimeException malformedGraph) {
            LOGGER.warn("Skipping malformed charred model graph for block {}", id, malformedGraph);
            return Set.of();
        }
    }

    private static JsonObject readJson(Resource resource, ResourceLocation id) {
        try (Reader reader = resource.openAsReader()) {
            return JsonParser.parseReader(reader).getAsJsonObject();
        } catch (IOException | RuntimeException exception) {
            LOGGER.warn("Unable to inspect charred model dependency {}", id, exception);
            return null;
        }
    }

    private static SpriteContents load(ResourceLocation original, boolean smoldering, Resource resource) {
        // Custom sprite loaders may interpret source IDs or ignore pixels. Generated ordinary sprites
        // intentionally retain animation metadata, but must not rerun that source-specific loader.
        Resource ordinary = new Resource(resource.source(), resource::open,
                () -> withoutCustomLoader(resource.metadata()));
        SpriteContents contents = SpriteLoader.loadSprite(spriteId(original, smoldering), ordinary);
        if (contents == null) return null;
        try {
            NativeImage image = contents.getOriginalImage();
            for (int y = 0; y < image.getHeight(); y++) {
                for (int x = 0; x < image.getWidth(); x++) {
                    image.setPixelRGBA(x, y, CharredTextures.transform(image.getPixelRGBA(x, y),
                            x % contents.width(), y % contents.height(), smoldering));
                }
            }
            return contents;
        } catch (RuntimeException | Error exception) {
            contents.close();
            throw exception;
        }
    }

    static ResourceMetadata withoutCustomLoader(ResourceMetadata metadata) {
        return new ResourceMetadata() {
            @Override
            public <T> Optional<T> getSection(MetadataSectionSerializer<T> serializer) {
                // Fusion also supplies a source-specific loader and shared non-pixel placeholders.
                return serializer == ForgeTextureMetadata.SERIALIZER || "fusion".equals(serializer.getMetadataSectionName())
                        ? Optional.empty() : metadata.getSection(serializer);
            }
        };
    }

    @Override
    public SpriteSourceType type() {
        throw new UnsupportedOperationException("Programmatic sprite source has no serialized atlas codec");
    }
}
