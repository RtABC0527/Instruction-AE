package com.github.rtabc.instruction_ae.program.services.resource.resource;

import appeng.api.stacks.AEKey;
import org.jetbrains.annotations.Nullable;

import java.util.*;

public final class ResourceParserRegistries {
    private static final Map<ResourceType, ResourceParser> REGISTRY = new LinkedHashMap<>();

    public static synchronized void register(ResourceParser parser) {
        REGISTRY.put(parser.getType(), parser);
    }

    public static ResourceParser get(ResourceType type) { return REGISTRY.get(type); }

    /**
     * parse from type and resourceId, return {@code null} when not found
     * */
    @Nullable
    public static ResourceKey parse(ResourceType type, String id) {
        ResourceParser a = REGISTRY.get(type);
        return a == null ? null : a.parse(id);
    }

    /**
     * parse from AEKey
     * */
    @Nullable
    public static ResourceKey parse(AEKey key) {
        if (key == null) return null;
        for (ResourceParser parser : REGISTRY.values()) {
            ResourceKey rk = parser.parse(key);
            if (rk != null) return rk;
        }
        return null;
    }

    /**
     * parse from string typeName + ":" + resourceId
     * <p>Examples:
     * <blockquote><pre>
     *     "item:minecraft:stone"  -> ResourceKey(ResourceType.ITEM, "minecraft:stone")
     *     "fluid:minecraft:water" -> ResourceKey(ResourceType.FLUID, "minecraft:water")
     *     "minecraft:stone"       -> ResourceKey(ResourceType.ITEM, "minecraft:stone")
     *     "minecraft:water"       -> IllegalArgumentException("Unknown resource location: minecraft:water");
     * </pre></blockquote></p>
     *
     * @param fullPath Full Path, when lacking typeName, find in default type:ITEM
     * */
    @Nullable
    public static ResourceKey parseFullID(String fullPath) {
        if (fullPath == null || fullPath.isEmpty()) return null;

        int colon = fullPath.indexOf(':');
        int colonNum = Math.toIntExact(fullPath.chars().filter(c -> c == ':').count());
        String path;
        ResourceParser k;
        String type = "item";//default type : item

        if (colonNum == 2) {
            //like "item:minecraft:stone"
            type = fullPath.substring(0, colon).trim().toLowerCase(Locale.ROOT);
            path = fullPath.substring(colon + 1);
            k = REGISTRY.get(ResourceType.byId(type));
        }else if (colonNum == 1) {
            //like "minecraft:stone"
            path = fullPath;
            k = REGISTRY.get(ResourceType.byId(type));
        }else {
            throw new IllegalArgumentException("Unknown resource location: " + fullPath);
        }
        return k == null ? null : k.parse(path);
    }
}
