package com.github.rtabc.instruction_ae.program.services.program.execute;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramBudgetException;

/**
 * Script Execution Budget
 *
 * <p><b>unlimited when 0 or negative</b>; only useful for tests, see {@link #unlimited()}.</p>
 *
 * <p><b>when to check</b>: whenever an API call goes through {@link #consumeOperation()}</p>
 *
 * <p><b>start time</b>: the moment it is constructed, reset with {@link #reset()}</p>
 *
 * <p><b>Not thread safe</b></p>
 */
public final class ProgramExecutionBudget {

    public final long maxMillis;
    public final long maxOperations;
    public final long maxLogLines;
    public final int  maxBatchesPerTransfer;

    private long startNanos;
    private long operations;
    private long logLines;

    private ProgramExecutionBudget(Builder b) {
        this.maxMillis              = b.maxMillis;
        this.maxOperations          = b.maxOperations;
        this.maxLogLines            = b.maxLogLines;
        this.maxBatchesPerTransfer  = b.maxBatchesPerTransfer;
        this.startNanos             = System.nanoTime();
    }

    public static Builder builder() { return new Builder(); }

    /**
     * only for test
     */
    public static ProgramExecutionBudget unlimited() { return builder().build(); }

    public void reset() {
        startNanos = System.nanoTime();
        operations = 0;
        logLines = 0;
    }

    public long elapsedMillis() {
        return (System.nanoTime() - startNanos) / 1_000_000L;
    }

    public long remainingMillis() {
        if (maxMillis <= 0) return Long.MAX_VALUE;
        return maxMillis - elapsedMillis();
    }

    /** check time */
    public void checkTime() {
        if (maxMillis <= 0) return;
        long elapsed = elapsedMillis();
        if (elapsed > maxMillis) {
            throw new ProgramBudgetException("time", maxMillis, elapsed);
        }
    }

    public void consumeOperation() {
        checkTime();
        operations++;
        if (maxOperations > 0 && operations > maxOperations) {
            throw new ProgramBudgetException("operations", maxOperations, operations);
        }
    }
    public long getOperations() { return operations; }

    /** Remaining operations; {@link Long#MAX_VALUE} when no limit is configured. */
    public long remainingOperations() {
        if (maxOperations <= 0) return Long.MAX_VALUE;
        return maxOperations - operations;
    }

    public void consumeLog() {
        logLines++;
        if (maxLogLines > 0 && logLines > maxLogLines) {
            throw new ProgramBudgetException("logLines", maxLogLines, logLines);
        }
    }
    public long getLogLines() { return logLines; }

    /** transfer max batch */
    public int maxBatchesPerTransfer() { return maxBatchesPerTransfer; }

    public static final class Builder {
        private long maxMillis             = 10L;   // 10ms
        private long maxOperations         = 200L;
        private long maxLogLines           = 1000L;
        private int  maxBatchesPerTransfer = 100;

        public Builder maxMillis(long v)             { this.maxMillis = v; return this; }
        public Builder maxOperations(long v)         { this.maxOperations = v; return this; }
        public Builder maxLogLines(long v)           { this.maxLogLines = v; return this; }
        public Builder maxBatchesPerTransfer(int v)  { this.maxBatchesPerTransfer = v; return this; }

        public ProgramExecutionBudget build() { return new ProgramExecutionBudget(this); }
    }
}