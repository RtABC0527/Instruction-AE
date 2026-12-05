package com.github.rtabc.instruction_ae.program.services.resource.resource;

import javax.annotation.Nullable;
import java.util.*;

public class ResourceType {
    private final String id;
    public ResourceType(String id) {
        this.id = id;
    }
    public String getID() {return id;}

    private static final Map<String, ResourceType> BY_ID = new LinkedHashMap<>();
    private static final List<ResourceType> ORDERED = new ArrayList<>();

    public static final ResourceType ITEM = register("item");
    public static final ResourceType FLUID = register("fluid");
    public static final ResourceType ENERGY = register("energy");

    public static synchronized ResourceType register(String id) {
        ResourceType resourceType = new ResourceType(id);
        if (BY_ID.putIfAbsent(id, resourceType) != null) {
            throw new IllegalStateException("Duplicate resource id: " + id);
        }
        ORDERED.add(resourceType);
        return resourceType;
    }

    public static ResourceType byId(String id) throws NullPointerException {
        return Objects.requireNonNull(BY_ID.get(id), "Cannot find resource id: " + id);
    }

    public static List<ResourceType> all() {
        return Collections.unmodifiableList(ORDERED);
    }
}
