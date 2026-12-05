package com.github.rtabc.instruction_ae.program.services.resource.resource;

import appeng.api.stacks.AEKey;

public final class ResourceStack {
    private final ResourceKey key;
    private final long amount;

    public ResourceStack(ResourceKey key, long amount) {
        this.key = key;
        this.amount = Math.max(0, amount);
    }

    public ResourceKey getKey() { return key; }
    public long getAmount() { return amount; }
    public boolean isEmpty() { return key == null || amount <= 0; }

    public ResourceType getType() { return key == null ? null : key.getType(); }
    public String getID() { return key == null ? "" : key.getID(); }
    public String getDisplayName() { return key == null ? "" : key.getDisplayName(); }

    /** @return a new ResourceStack with newAmount*/
    public ResourceStack withAmount(long newAmount) {
        return new ResourceStack(key, newAmount);
    }

    public ResourceStack split(long take) {
        return new ResourceStack(key, Math.min(take, amount));
    }

    public boolean isSameResource(ResourceStack other) {
        if (other == null) return false;
        if (key == null) return other.key == null;
        return key.equals(other.key);
    }

    @Override public String toString() {
        return isEmpty() ? "empty" : getID() + " x" + amount;
    }
}
