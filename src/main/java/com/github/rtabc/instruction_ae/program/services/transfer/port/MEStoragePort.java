package com.github.rtabc.instruction_ae.program.services.transfer.port;

import appeng.api.config.Actionable;
import appeng.api.networking.security.IActionSource;
import appeng.api.stacks.AEKey;
import appeng.api.storage.MEStorage;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;

/**
 * ME network endpoint. A thin wrapper around {@link MEStorage}; nothing is cached.
 */
public final class MEStoragePort implements ResourcePort {

    private final MEStorage storage;

    public MEStoragePort(MEStorage storage) {
        this.storage = storage;
    }

    @Override
    public String describe() {
        return "ME storage";
    }

    @Override
    public long insert(ResourceStack stack, TransferOptions options) {
        return rawOperate(stack, Actionable.MODULATE, true);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferOptions options) {
        return rawOperate(stack, Actionable.SIMULATE, true);
    }

    @Override
    public long extract(ResourceStack stack, TransferOptions options) {
        return rawOperate(stack, Actionable.MODULATE, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferOptions options) {
        return rawOperate(stack, Actionable.SIMULATE, false);
    }

    private long rawOperate(ResourceStack stack, Actionable actionable, boolean insert) {
        if (storage == null || stack.getKey() == null) {
            return 0L;
        }

        AEKey key = stack.getKey().toAEKey();
        if (key == null) {
            return 0L;
        }

        return insert
                ? storage.insert(key, stack.getAmount(), actionable, IActionSource.empty())
                : storage.extract(key, stack.getAmount(), actionable, IActionSource.empty());
    }
}
