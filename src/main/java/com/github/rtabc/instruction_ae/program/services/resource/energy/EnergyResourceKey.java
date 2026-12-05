package com.github.rtabc.instruction_ae.program.services.resource.energy;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;

public final class EnergyResourceKey implements ResourceKey {
    public static final EnergyResourceKey INSTANCE = new EnergyResourceKey();
    private EnergyResourceKey() {}
    @Override public ResourceType getType() { return ResourceType.ENERGY; }
    @Override public String getID() { return "energy"; }
    @Override public String getDisplayName() { return "Energy"; }
}
