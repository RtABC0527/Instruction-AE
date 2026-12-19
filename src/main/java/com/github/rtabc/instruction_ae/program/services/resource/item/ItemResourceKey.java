package com.github.rtabc.instruction_ae.program.services.resource.item;

import appeng.api.stacks.AEItemKey;
import appeng.api.stacks.AEKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraft.world.item.ItemStack;

import java.util.Objects;

public record ItemResourceKey(AEItemKey delegate) implements ResourceKey {
    public ItemResourceKey(AEItemKey delegate) {
        this.delegate = Objects.requireNonNull(delegate);
    }

    @Override
    public ResourceType getType() {
        return ResourceType.ITEM;
    }

    @Override
    public String getID() {
        return delegate.getId().toString();
    }

    @Override
    public String getDisplayName() {
        return delegate.getDisplayName().getString();
    }

    public int getMaxStackSize() {
        return delegate.getMaxStackSize();
    }

    public ItemStack toStack(long amount) {
        return delegate.toStack((int) Math.min(amount, getMaxStackSize()));
    }

    @Override
    public AEKey toAEKey() {
        return delegate;
    }

    @Override
    public boolean equals(Object o) {
        return o instanceof ItemResourceKey k && delegate.equals(k.delegate);
    }

    @Override
    public String toString() {
        return getID();
    }
}
