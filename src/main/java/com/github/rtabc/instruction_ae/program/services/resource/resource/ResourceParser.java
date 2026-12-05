package com.github.rtabc.instruction_ae.program.services.resource.resource;

import appeng.api.stacks.AEKey;

public interface ResourceParser {
    ResourceType getType();

    /** DO NOT throw error when not found, return null instead.*/
    ResourceKey parse(String id);
    default ResourceKey parse(AEKey key){
        return null;
    }
}
