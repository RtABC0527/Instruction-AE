package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;

/**
 * A storage endpoint with its handler already resolved.
 *
 * <p>Ports are created by {@link ResourceTransfer} when a transfer starts and only live for
 * that transfer, so a single transfer resolves each block's capability at most once.</p>
 *
 * <p>None of these methods throw: a missing handler, a resource mismatch or a stale endpoint
 * all return 0.</p>
 */
public interface ResourcePort {

    String describe();

    long insert(ResourceStack stack, TransferOptions options);

    long extract(ResourceStack stack, TransferOptions options);

    long simulateInsert(ResourceStack stack, TransferOptions options);

    long simulateExtract(ResourceStack stack, TransferOptions options);
}
