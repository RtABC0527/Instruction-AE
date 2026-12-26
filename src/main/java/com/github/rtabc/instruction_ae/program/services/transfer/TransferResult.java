package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import org.graalvm.polyglot.HostAccess;

/**
 * Result of a single transfer, as seen from the script side.
 *
 * <p>{@code status} is the coarse verdict, {@code failure} the structured reason, and
 * {@code reason} the human-readable sentence kept for older scripts.</p>
 */
public class TransferResult {

    public enum Status {
        SUCCESS,
        PARTIAL,
        FAILED,
        CANCELLED
    }

    public enum FailureReason {
        /** Finished without any failure. */
        NONE,
        /** Nothing was planned: no endpoint, empty source or refusing destination. */
        NO_MOVES,
        /** The source ran dry while executing. */
        SRC_EMPTY,
        /** The destination refused while executing. */
        DST_REJECTED,
        /** The insert was short and the rollback left a loss. */
        ROLLBACK,
        /** The execution budget ran out. */
        BUDGET,
        /** A port returned a value outside its contract; see {@code getLost()} for the damage. */
        PORT_CONTRACT,
        /** The target insert threw and its inventory state is unknown; no rollback was attempted. */
        UNKNOWN
    }

    private final Status status;
    private final ResourceStack stack;
    private final TransferConfig cfg;
    private final long transferred;
    private final String reason;
    private final long lost;
    private final int failedAt;
    private final FailureReason failure;

    public TransferResult(Status status, ResourceStack stack, TransferConfig cfg,
                          long transferred, String reason) {
        this(status, stack, cfg, transferred, reason, 0L, -1, FailureReason.NONE);
    }

    public TransferResult(Status status, ResourceStack stack, TransferConfig cfg,
                          long transferred, String reason, long lost, int failedAt,
                          FailureReason failure) {
        this.status = status;
        this.stack = stack;
        this.cfg = cfg;
        this.transferred = transferred;
        this.reason = reason;
        this.lost = lost;
        this.failedAt = failedAt;
        this.failure = failure;
    }

    public static TransferResult success(ResourceStack stack, TransferConfig cfg, long transferred) {
        return new TransferResult(Status.SUCCESS, stack, cfg, transferred, null);
    }

    public static TransferResult partial(ResourceStack stack, TransferConfig cfg, long transferred, String reason) {
        return new TransferResult(Status.PARTIAL, stack, cfg, transferred, reason);
    }

    public static TransferResult failed(ResourceStack stack, TransferConfig cfg, String reason) {
        return new TransferResult(Status.FAILED, stack, cfg, 0L, reason);
    }

    public static TransferResult cancelled(ResourceStack stack, TransferConfig cfg, long transferred) {
        return new TransferResult(Status.CANCELLED, stack, cfg, transferred, "cancelled");
    }

    @HostAccess.Export public boolean isSuccess() {return status == Status.SUCCESS;}
    @HostAccess.Export public boolean isPartial() {return status == Status.PARTIAL;}
    @HostAccess.Export public boolean isFailed() {return status == Status.FAILED;}
    @HostAccess.Export public boolean isCancelled() {return status == Status.CANCELLED;}
    @HostAccess.Export public boolean isOK() {return status == Status.SUCCESS || status == Status.PARTIAL;}

    @HostAccess.Export public long getTransferred() {return transferred;}
    @HostAccess.Export public String getReason() {return reason == null ? "" : reason;}
    @HostAccess.Export public ResourceStack getStack() {return stack;}
    @HostAccess.Export public TransferConfig getConfig() {return cfg;}

    /** Structured failure reason, e.g. {@code DST_REJECTED}. */
    @HostAccess.Export public String getReasonCode() {return failure.name();}
    /** Amount actually lost when the rollback failed. */
    @HostAccess.Export public long getLost() {return lost;}
    /** Index of the Move that failed, -1 when there was no failure. */
    @HostAccess.Export public int getFailedAt() {return failedAt;}
}
