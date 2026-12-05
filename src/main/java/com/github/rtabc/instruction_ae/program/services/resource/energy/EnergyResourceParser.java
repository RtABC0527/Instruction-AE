package com.github.rtabc.instruction_ae.program.services.resource.energy;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;

public class EnergyResourceParser implements ResourceParser {
    @Override public ResourceType getType() {return ResourceType.ENERGY;}
    @Override public ResourceKey parse(String id) {
        return EnergyResourceKey.INSTANCE;
    }
}
