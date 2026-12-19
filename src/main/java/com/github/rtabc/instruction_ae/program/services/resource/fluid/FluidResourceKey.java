package com.github.rtabc.instruction_ae.program.services.resource.fluid;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraftforge.fluids.FluidStack;

public record FluidResourceKey(AEFluidKey delegate) implements ResourceKey {

    @Override
    public ResourceType getType() {
        return ResourceType.FLUID;
    }

    @Override
    public String getID() {
        return delegate.getId().toString();
    }

    @Override
    public String getDisplayName() {
        return delegate.getDisplayName().getString();
    }

    @Override
    public AEKey toAEKey() {
        return delegate;
    }

    public FluidStack toFluidStack(int mb) {
        return new FluidStack(delegate.getFluid(), mb);
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof FluidResourceKey k && delegate.equals(k.delegate);
    }

    @Override
    public String toString() {
        return getID();
    }
}
