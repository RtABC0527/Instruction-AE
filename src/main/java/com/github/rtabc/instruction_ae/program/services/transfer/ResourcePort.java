package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;

/**
 * A storage endpoint with its handler already resolved.
 *
 * <p>Ports are created by {@link ResourceTransfer} when a transfer starts and only live for
 * that transfer, so a single transfer resolves each block's capability at most once.</p>
 *
 * <h2>Contract</h2>
 * <ul>
 *   <li>{@code stack.amount()} is an upper bound. The result of {@code insert} and {@code extract}
 *       must be the amount that <em>actually</em> changed, in {@code [0, stack.amount()]}.</li>
 *   <li>{@code simulateInsert} and {@code simulateExtract} return how much of the request would
 *       change, also in {@code [0, stack.amount()]}; they must not return the handler's total
 *       free space or total stock.</li>
 *   <li>A missing handler, a resource mismatch or a stale endpoint returns 0.</li>
 * </ul>
 *
 * <p>A port that returns more than it was offered is a contract violation. Because the real
 * inventory may already have changed, the executor compensates by rolling the excess back and
 * reports any amount it cannot return as {@code lost}.</p>
 *
 * <p>The executor cannot repair a port that changes inventory internally but reports a different
 * amount. Keeping the return value and the real inventory change identical is the
 * implementation's responsibility.</p>
 *
 * <p>Ports should not throw unexpectedly. If an insert/extract implementation throws, it must
 * either have made no inventory change or be able to report the actual change; the executor
 * cannot infer the amount from an exception. A target insert that throws is reported as
 * {@code UNKNOWN} and is not blindly rolled back.</p>
 */
public interface ResourcePort {

    String describe();

    /**
     * Identity of the physical storage behind this port. Two ports with the same identity are
     * treated as the same endpoint by the planner, even when they use different faces.
     */
    default Object storageIdentity() {
        return this;
    }

    long insert(ResourceStack stack, TransferConfig config);

    /**
     * Puts resources back after an extract from this port, using the same side, handler and
     * slots the extract came from rather than the target-facing insert configuration.
     *
     * <p>The default falls back to {@link #insert}. Ports whose extract endpoint differs from
     * their insert endpoint (different faces, slot filters or capability instances) must
     * override this; otherwise a failed move can lose resources that have nowhere to return.</p>
     */
    default long rollbackInsert(ResourceStack stack, TransferConfig config) {
        return insert(stack, config);
    }

    long extract(ResourceStack stack, TransferConfig config);

    long simulateInsert(ResourceStack stack, TransferConfig config);

    long simulateExtract(ResourceStack stack, TransferConfig config);
}
