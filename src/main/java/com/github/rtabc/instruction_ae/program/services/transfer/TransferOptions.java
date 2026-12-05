package com.github.rtabc.instruction_ae.program.services.transfer;

import net.minecraft.core.Direction;

import java.util.ArrayList;
import java.util.List;

/**
 * Immutable snapshot of {@link TransferConfig}.
 *
 * <p>The config held by a script is mutable, so it is snapshotted when a transfer starts.
 * Editing it later neither affects the transfer already submitted nor any result that has
 * been handed back.</p>
 *
 * <p>A {@code null} slot list means "all slots".</p>
 */
public record TransferOptions(
        long batchMax,
        Direction insertSide,
        List<Integer> insertSlots,
        Direction extractSide,
        List<Integer> extractSlots,
        TransferConfig.TransferStrategy strategy
) {

    public TransferOptions {
        if (strategy == null) {
            strategy = TransferConfig.TransferStrategy.AVERAGE;
        }
    }

    public static TransferOptions of(TransferConfig cfg) {
        return new TransferOptions(
                cfg.getBatchMax(),
                cfg.getInsertSide(),
                boxed(cfg.getInsertSlots()),
                cfg.getExtractSide(),
                boxed(cfg.getExtractSlots()),
                cfg.getStrategy()
        );
    }

    /**
     * Upper bound of a single Move: the whole batch when batchMax is unset, never above the
     * amount planned for this transfer.
     */
    public long effectiveBatchMax(long planned) {
        if (planned <= 0) {
            return 1L;
        }
        long max = batchMax <= 0 ? planned : Math.min(batchMax, planned);
        return Math.max(1L, max);
    }

    private static List<Integer> boxed(int[] values) {
        if (values == null) {
            return null;
        }
        List<Integer> out = new ArrayList<>(values.length);
        for (int value : values) {
            out.add(value);
        }
        return List.copyOf(out);
    }
}
