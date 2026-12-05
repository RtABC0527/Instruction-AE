package com.github.rtabc.instruction_ae.program.services.resource.fluid;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.material.Fluid;
import net.minecraft.world.level.material.Fluids;
import net.minecraftforge.fluids.FluidStack;

public final class FluidResourceParser implements ResourceParser {
    @Override public ResourceType getType() { return ResourceType.FLUID; }
    @Override public ResourceKey parse(String id) {
        try {
            ResourceLocation loc = ResourceLocation.parse(id);
            Fluid fluid = BuiltInRegistries.FLUID.get(loc);
            if (fluid == Fluids.EMPTY) return null;
            return new FluidResourceKey(AEFluidKey.of(new FluidStack(fluid,1)));
        } catch (Exception e) {
            return null;   // invalid id
        }
    }

    @Override
    public ResourceKey parse(AEKey key) {
        return key instanceof AEFluidKey f ? new FluidResourceKey(f) : null;
    }
}
