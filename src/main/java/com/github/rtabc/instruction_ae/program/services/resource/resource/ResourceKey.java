package com.github.rtabc.instruction_ae.program.services.resource.resource;

import appeng.api.stacks.AEKey;

public interface ResourceKey {
    ResourceType getType();
    String getID();
    String getDisplayName();

    default AEKey toAEKey() {
        return null;
    }
}
