package com.bettercontent.betterwildfire;

import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraftforge.client.textures.ForgeTextureMetadata;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

class CharredSpriteMetadataTest {
    @Test void generatedIdsKeepNamespaceAndFullSourcePathWithoutCollisions() {
        assertEquals(new ResourceLocation("better_wildfire:charred/flowers/flora/petal"),
                CharredSpriteSource.spriteId(new ResourceLocation("flowers:flora/petal"), false));
        assertEquals(new ResourceLocation("better_wildfire:smoldering/minecraft/block/oak_log_top"),
                CharredSpriteSource.spriteId(new ResourceLocation("minecraft:block/oak_log_top"), true));
        assertNotEquals(CharredSpriteSource.spriteId(new ResourceLocation("a:block/log"), false),
                CharredSpriteSource.spriteId(new ResourceLocation("b:block/log"), false));
    }

    @Test void preservesAnimationOrderTimingInterpolationAndNonSquareFrameShape() throws Exception {
        String json = """
                {"animation":{"width":8,"height":4,"frametime":7,"interpolate":true,
                  "frames":[2,{"index":0,"time":3},1]},"forge":{"loader":"unregistered:ignored"}}
                """;
        ResourceMetadata source = ResourceMetadata.fromJsonStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        ResourceMetadata filtered = CharredSpriteSource.withoutCustomLoader(source);
        AnimationMetadataSection animation = filtered.getSection(AnimationMetadataSection.SERIALIZER).orElseThrow();
        assertEquals(8, animation.calculateFrameSize(16, 12).width());
        assertEquals(4, animation.calculateFrameSize(16, 12).height());
        assertEquals(7, animation.getDefaultFrameTime());
        assertTrue(animation.isInterpolatedFrames());
        List<String> frames = new ArrayList<>();
        animation.forEachFrame((index, time) -> frames.add(index + ":" + time));
        assertEquals(List.of("2:7", "0:3", "1:7"), frames);
        // Must not invoke/parse a custom loader that expects the original source ID and pixels.
        assertTrue(filtered.getSection(ForgeTextureMetadata.SERIALIZER).isEmpty());
    }

    @Test void absentAnimationMetadataStaysAbsent() {
        assertTrue(CharredSpriteSource.withoutCustomLoader(ResourceMetadata.EMPTY)
                .getSection(AnimationMetadataSection.SERIALIZER).isEmpty());
    }
}
