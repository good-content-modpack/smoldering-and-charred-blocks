package com.goodcontent.smolderingblocks;

import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import net.minecraft.resources.ResourceLocation;
import org.junit.jupiter.api.Test;

import java.util.HashMap;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.atomic.AtomicInteger;

import static org.junit.jupiter.api.Assertions.*;

class CharredTextureDependenciesTest {
    private static ResourceLocation id(String value) { return new ResourceLocation(value); }
    private static JsonObject json(String value) { return JsonParser.parseString(value).getAsJsonObject(); }

    @Test void visitsWeightedMultipartModelsAndParentsAcrossNamespaces() {
        Map<ResourceLocation, JsonObject> files = new HashMap<>();
        files.put(id("flora:blockstates/flower.json"), json("""
                {"multipart":[{"apply":[{"model":"flora:block/a","weight":2},
                {"model":"flora:block/b"}]},{"apply":{"model":"flora:block/a"}}]}
                """));
        files.put(id("flora:models/block/a.json"), json("""
                {"parent":"base:block/cross","textures":{"cross":"pack:flowers/crimson","particle":"#cross"}}
                """));
        files.put(id("flora:models/block/b.json"), json("""
                {"textures":{"all":"flora:block/leaves","particle":"#all"}}
                """));
        files.put(id("base:models/block/cross.json"), json("""
                {"textures":{"detail":"base:special/detail"}}
                """));
        AtomicInteger parentReads = new AtomicInteger();
        CharredTextureDependencies graph = new CharredTextureDependencies(file -> {
            if (file.equals(id("base:models/block/cross.json"))) parentReads.incrementAndGet();
            return files.get(file);
        });
        assertEquals(Set.of(id("pack:flowers/crimson"), id("flora:block/leaves"), id("base:special/detail")),
                graph.forBlock(id("flora:flower")));
        graph.forBlock(id("flora:flower"));
        assertEquals(1, parentReads.get(), "Shared model parents parsed only once per reload");
    }

    @Test void reloadUsesNewSelectedResourcesNotPreviousGraphCache() {
        Map<ResourceLocation, JsonObject> files = new HashMap<>();
        files.put(id("demo:blockstates/log.json"), json("{\"variants\":{\"\":{\"model\":\"demo:block/log\"}}}"));
        files.put(id("demo:models/block/log.json"), json("{\"textures\":{\"all\":\"pack:first\"}}"));
        assertEquals(Set.of(id("pack:first")), new CharredTextureDependencies(files::get).forBlock(id("demo:log")));
        files.put(id("demo:models/block/log.json"), json("{\"textures\":{\"all\":\"pack:override\"}}"));
        assertEquals(Set.of(id("pack:override")), new CharredTextureDependencies(files::get).forBlock(id("demo:log")));
    }

    @Test void collectsOnlyExplicitCustomLoaderRefsExcludesGeneratedTexturesAndTerminatesCycles() {
        Map<ResourceLocation, JsonObject> files = new HashMap<>();
        files.put(id("demo:blockstates/log.json"), json("""
                {"variants":{"a":{"model":"demo:block/custom_child"},"b":{"model":"demo:block/cycle"}}}
                """));
        files.put(id("demo:models/block/custom_child.json"), json("""
                {"parent":"demo:block/custom","textures":{"all":"demo:explicit_child_texture"}}
                """));
        files.put(id("demo:models/block/custom.json"), json("""
                {"loader":"other:special","textures":{"all":"demo:custom"}}
                """));
        files.put(id("demo:models/block/cycle.json"), json("""
                {"parent":"demo:block/cycle","textures":{"all":"demo:block/real",
                "particle":"smoldering_blocks:charred/demo/block/real","side":"#all"}}
                """));
        assertEquals(Set.of(id("demo:block/real"), id("demo:explicit_child_texture"), id("demo:custom")),
                new CharredTextureDependencies(files::get).forBlock(id("demo:log")));
    }

    @Test void absentBlockstateDoesNotTriggerBroadTextureScan() {
        assertTrue(new CharredTextureDependencies(file -> null).forBlock(id("demo:missing")).isEmpty());
    }
}
