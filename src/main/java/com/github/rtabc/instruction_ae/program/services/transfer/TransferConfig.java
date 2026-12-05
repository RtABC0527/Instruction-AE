package com.github.rtabc.instruction_ae.program.services.transfer;

import net.minecraft.core.Direction;
import org.graalvm.polyglot.HostAccess;
import org.jetbrains.annotations.NotNull;

import javax.annotation.Nullable;

/**
 * Transfer parameters built by scripts (mutable builder).
 *
 * <p>Planning and execution work on its snapshot {@link TransferOptions}; editing this object
 * afterwards does not affect a transfer that was already submitted.</p>
 */
public final class TransferConfig {
    @HostAccess.Export public long getBatchMax() {
        return batchMax;
    }
    @HostAccess.Export public TransferConfig batchMax(long batchMax) {
        this.batchMax = batchMax;
        return this;
    }

    @HostAccess.Export public @Nullable Direction getInsertSide() {
        return insertSide;
    }
    @HostAccess.Export public TransferConfig insertSide(Direction insertSide) {
        this.insertSide = insertSide;
        return this;
    }

    @HostAccess.Export public int[] getInsertSlots() {
        return insertSlots;
    }
    @HostAccess.Export public TransferConfig insertSlots(int[] insertSlots) {
        this.insertSlots = insertSlots;
        return this;
    }

    @HostAccess.Export public @Nullable Direction getExtractSide() {
        return extractSide;
    }
    @HostAccess.Export public TransferConfig extractSide(Direction extractSide) {
        this.extractSide = extractSide;
        return this;
    }

    @HostAccess.Export public int[] getExtractSlots() {
        return extractSlots;
    }

    @HostAccess.Export public TransferConfig extractSlots(int[] extractSlots) {
        this.extractSlots = extractSlots;
        return this;
    }

    @HostAccess.Export public @NotNull TransferStrategy getStrategy() {
        return strategy;
    }

    @HostAccess.Export public TransferConfig strategy(@NotNull String strategy) {
        this.strategy = TransferStrategy.valueOf(strategy);
        return this;
    }

    public enum TransferStrategy {
        AVERAGE,
        PRIORITY,
        RANDOM
    }

    private long batchMax = Long.MAX_VALUE;
    @Nullable private Direction insertSide;
    @Nullable private int[] insertSlots;
    @Nullable private Direction extractSide;
    @Nullable private int[] extractSlots;
    @NotNull private TransferStrategy strategy = TransferStrategy.AVERAGE;
}
