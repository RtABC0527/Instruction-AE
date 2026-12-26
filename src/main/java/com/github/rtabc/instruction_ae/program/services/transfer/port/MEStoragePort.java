package com.github.rtabc.instruction_ae.program.services.transfer.port;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;

/**
 * ME network endpoint. A thin wrapper around {@link MEStorage}; nothing is cached.
 */
public final class MEStoragePort implements ResourcePort {

    private final MEStorage storage;

    public MEStoragePort(MEStorage storage) {
        this.storage = storage;
    }

    @Override
    public Object storageIdentity() {
        return storage;
    }

    @Override
    public String describe() {
        return "ME storage";
    }

    @Override
    public long insert(ResourceStack stack, TransferConfig config) {
        return rawOperate(stack, Actionable.MODULATE, true);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferConfig config) {
        return rawOperate(stack, Actionable.SIMULATE, true);
    }

    @Override
    public long extract(ResourceStack stack, TransferConfig config) {
        return rawOperate(stack, Actionable.MODULATE, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferConfig config) {
        return rawOperate(stack, Actionable.SIMULATE, false);
    }

    private long rawOperate(ResourceStack stack, Actionable actionable, boolean insert) {
        if (storage == null || stack.key() == null) {
            return 0L;
        }

        AEKey key = stack.key().toAEKey();
        if (key == null) {
            return 0L;
        }

        return insert
                ? storage.insert(key, stack.amount(), actionable, IActionSource.empty())
                : storage.extract(key, stack.amount(), actionable, IActionSource.empty());
    }
}
