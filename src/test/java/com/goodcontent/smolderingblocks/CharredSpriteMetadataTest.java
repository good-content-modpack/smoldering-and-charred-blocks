package com.goodcontent.smolderingblocks;

import net.minecraft.client.resources.metadata.animation.AnimationMetadataSection;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.packs.resources.ResourceMetadata;
import net.minecraft.server.packs.metadata.MetadataSectionSerializer;
import com.google.gson.JsonObject;
import net.minecraftforge.client.textures.ForgeTextureMetadata;
import org.junit.jupiter.api.Test;

import java.io.ByteArrayInputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CharredSpriteMetadataTest {
    @Test void generatedIdsKeepNamespaceAndFullSourcePathWithoutCollisions() {
        assertEquals(new ResourceLocation("smoldering_blocks:charred/flowers/flora/petal"),
                CharredSpriteSource.spriteId(new ResourceLocation("flowers:flora/petal"), false));
        assertEquals(new ResourceLocation("smoldering_blocks:smoldering/minecraft/block/oak_log_top"),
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

    @Test void sourceSpecificLoadersAreNeverInvokedAndOriginalMetadataIsUntouched() throws Exception {
        String json = """
                {"animation":{"width":8,"height":4,"frametime":7},
                 "fusion":{"type":"unregistered:must_not_run"},
                 "unrelated":{"value":"preserved"},
                 "forge":{"loader":"unregistered:must_not_run"}}
                """;
        ResourceMetadata source = ResourceMetadata.fromJsonStream(new ByteArrayInputStream(json.getBytes(StandardCharsets.UTF_8)));
        ResourceMetadata filtered = CharredSpriteSource.withoutCustomLoader(source);
        for (String section : List.of("fusion")) {
            AtomicInteger loaderCalls = new AtomicInteger();
            MetadataSectionSerializer<Object> loader = new MetadataSectionSerializer<>() {
                @Override public String getMetadataSectionName() { return section; }
                @Override public Object fromJson(JsonObject object) {
                    loaderCalls.incrementAndGet();
                    throw new IllegalStateException("source-specific loader invoked: " + section);
                }
            };
            // The actual Fusion metadata name must be rejected before parsing, without a hard
            // dependency on Fusion or a dummy sprite that could falsely imply native acceptance.
            assertTrue(filtered.getSection(loader).isEmpty(), section);
            assertEquals(0, loaderCalls.get(), "generated sprites must not parse source loader metadata");
            // The unfiltered source still contains the section and invokes its own serializer.
            assertThrows(IllegalStateException.class, () -> source.getSection(loader), section);
            assertEquals(1, loaderCalls.get());
        }
        MetadataSectionSerializer<JsonObject> unrelated = new MetadataSectionSerializer<>() {
            @Override public String getMetadataSectionName() { return "unrelated"; }
            @Override public JsonObject fromJson(JsonObject object) { return object.deepCopy(); }
        };
        JsonObject originalUnrelated = source.getSection(unrelated).orElseThrow();
        assertEquals("preserved", originalUnrelated.get("value").getAsString());
        assertEquals(originalUnrelated, filtered.getSection(unrelated).orElseThrow());
        assertEquals(originalUnrelated, source.getSection(unrelated).orElseThrow());
        assertTrue(filtered.getSection(ForgeTextureMetadata.SERIALIZER).isEmpty());
        AnimationMetadataSection animation = filtered.getSection(AnimationMetadataSection.SERIALIZER).orElseThrow();
        AnimationMetadataSection original = source.getSection(AnimationMetadataSection.SERIALIZER).orElseThrow();
        assertEquals(original.calculateFrameSize(16, 12), animation.calculateFrameSize(16, 12));
        assertEquals(8, animation.calculateFrameSize(16, 12).width());
        assertEquals(4, animation.calculateFrameSize(16, 12).height());
        assertEquals(7, animation.getDefaultFrameTime());
    }

    @Test void absentAnimationMetadataStaysAbsent() {
        assertTrue(CharredSpriteSource.withoutCustomLoader(ResourceMetadata.EMPTY)
                .getSection(AnimationMetadataSection.SERIALIZER).isEmpty());
    }
}
