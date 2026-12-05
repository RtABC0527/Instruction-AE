package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;

import java.util.LinkedHashMap;
import java.util.Map;

public final class ResourceTransferRegistries {

    private static final Map<ResourceType, ResourceTransfer> REGISTRY = new LinkedHashMap<>();

    private ResourceTransferRegistries() {
    }

    public static synchronized void register(ResourceType type, ResourceTransfer transfer) {
        REGISTRY.put(type, transfer);
    }

    /**
     * @return the endpoint factory for this resource type, or {@code null} when none is registered
     */
    public static ResourceTransfer get(ResourceType type) {
        return type == null ? null : REGISTRY.get(type);
    }
}
