package com.goodcontent.smolderingblocks;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;

/** Reload-local explicit JSON model graph. No native images or resource managers are retained.
 * Custom loader JSON can declare useful parent/texture references; this does not discover its
 * programmatic sprites or certify that its baked geometry is supported by the standard adapter.
 */
public final class CharredTextureDependencies {
    private final Function<ResourceLocation, JsonObject> reader;
    private final Map<ResourceLocation, Set<ResourceLocation>> models = new HashMap<>();
    private final Set<ResourceLocation> visiting = new HashSet<>();

    public CharredTextureDependencies(Function<ResourceLocation, JsonObject> reader) {
        this.reader = reader;
    }

    public Set<ResourceLocation> forBlock(ResourceLocation block) {
        Set<ResourceLocation> result = new LinkedHashSet<>();
        JsonObject state = reader.apply(file(block, "blockstates/"));
        if (state != null) collectModels(state, result);
        return result;
    }

    private void collectModels(JsonElement element, Set<ResourceLocation> result) {
        if (element.isJsonArray()) {
            element.getAsJsonArray().forEach(value -> collectModels(value, result));
        } else if (element.isJsonObject()) {
            JsonObject object = element.getAsJsonObject();
            if (object.has("model") && object.get("model").isJsonPrimitive()) {
                ResourceLocation model = ResourceLocation.tryParse(object.get("model").getAsString());
                if (model != null) result.addAll(textures(model));
            }
            object.entrySet().forEach(entry -> {
                if (!entry.getKey().equals("model")) collectModels(entry.getValue(), result);
            });
        }
    }

    private Set<ResourceLocation> textures(ResourceLocation model) {
        if (models.containsKey(model)) return models.get(model);
        if (!visiting.add(model)) return Set.of();
        Set<ResourceLocation> result = new LinkedHashSet<>();
        try {
            JsonObject json = reader.apply(file(model, "models/"));
            if (json != null) {
                if (json.has("parent")) {
                    ResourceLocation parent = ResourceLocation.tryParse(json.get("parent").getAsString());
                    if (parent != null) {
                        result.addAll(textures(parent));
                    }
                }
                if (json.has("textures") && json.get("textures").isJsonObject()) {
                    for (var entry : json.getAsJsonObject("textures").entrySet()) {
                        JsonElement texture = entry.getValue();
                        if (!texture.isJsonPrimitive()) continue;
                        String value = texture.getAsString();
                        if (value.startsWith("#")) continue;
                        ResourceLocation id = ResourceLocation.tryParse(value);
                        if (id != null && !id.getNamespace().equals("smoldering_blocks")) result.add(id);
                    }
                }
            }
        } finally {
            visiting.remove(model);
        }
        Set<ResourceLocation> immutable = Set.copyOf(result);
        models.put(model, immutable);
        return immutable;
    }

    private static ResourceLocation file(ResourceLocation id, String prefix) {
        return new ResourceLocation(id.getNamespace(), prefix + id.getPath() + ".json");
    }
}
