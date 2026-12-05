package com.github.rtabc.instruction_ae.program.services.resource.fluid;

import appeng.api.stacks.AEFluidKey;
import appeng.api.stacks.AEKey;
import com.github.rtabc.instruction_ae.program.services.resource.item.ItemResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraftforge.fluids.FluidStack;

public final class FluidResourceKey implements ResourceKey {
    private final AEFluidKey delegate;
    public FluidResourceKey(AEFluidKey delegate) { this.delegate = delegate; }

    @Override public ResourceType getType() { return ResourceType.FLUID; }
    @Override public String getID() { return delegate.getId().toString(); }
    @Override public String getDisplayName() { return delegate.getDisplayName().getString(); }

    public AEFluidKey getDelegate() { return delegate; }
    @Override public AEKey toAEKey() { return delegate; }
    public FluidStack toFluidStack(int mb) {
        return new FluidStack(delegate.getFluid(), mb);
    }

    @Override public boolean equals(Object o) {
        return o instanceof FluidResourceKey k && delegate.equals(k.delegate);
    }
    @Override public int hashCode() { return delegate.hashCode(); }
    @Override public String toString() { return getID(); }
}
