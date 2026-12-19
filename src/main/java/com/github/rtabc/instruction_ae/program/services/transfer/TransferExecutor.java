package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;

import java.util.List;

/**
 * Execution stage: follows the plan, rolls back on failure and stops.
 *
 * <p>Nothing is lost within a single step: every extract is paired with an insert, and whatever
 * cannot be inserted is put back into the source. The part that cannot be put back is counted
 * in {@code lost}.</p>
 */
public final class TransferExecutor {

    private TransferExecutor() {
    }

    public static TransferResult execute(TransferPlan plan,
                                         ResourceStack want,
                                         TransferConfig config,
                                         ProgramExecutionBudget budget) {
        if (plan == null || plan.isEmpty()) {
            return build(config, want, TransferResult.Status.FAILED, 0L, 0L, -1,
                    TransferResult.FailureReason.NO_MOVES);
        }

        List<TransferPlan.Move> moves = plan.moves();
        long moved = 0;
        long lost = 0;

        for (int i = 0; i < moves.size(); i++) {
            if (budget.remainingOperations() <= 0 || budget.remainingMillis() <= 0) {
                return build(config, want, TransferResult.Status.CANCELLED, moved, lost, i,
                        TransferResult.FailureReason.BUDGET);
            }
            budget.consumeOperation();

            TransferPlan.Move move = moves.get(i);

            long requested = move.amount();
            long got = move.from().extract(want.withAmount(requested), config);
            if (got <= 0) {
                return stop(config, want, moved, plan.planned(), lost, i,
                        TransferResult.FailureReason.SRC_EMPTY);
            }
            // A port that ignores its argument must not make the plan move more than asked.
            got = Math.min(got, requested);

            long put = move.to().insert(want.withAmount(got), config);
            put = Math.min(Math.max(put, 0L), got);
            moved += put;

            if (put < got) {
                long excess = got - put;
                long rollback = 0L;
                try {
                    rollback = move.from().insert(want.withAmount(excess), config);
                } catch (RuntimeException ignored) {
                    // A failed rollback is handled as a loss and counted below.
                }
                lost += Math.max(0L, excess - rollback);
                TransferResult.FailureReason reason = put == 0
                        ? TransferResult.FailureReason.DST_REJECTED
                        : TransferResult.FailureReason.ROLLBACK;
                return stop(config, want, moved, plan.planned(), lost, i, reason);
            }
        }

        return stop(config, want, moved, plan.planned(), lost, -1,
                TransferResult.FailureReason.NONE);
    }

    /**
     * Decides the status once the run stopped at some Move.
     */
    private static TransferResult stop(TransferConfig cfg,
                                       ResourceStack want,
                                       long moved,
                                       long planned,
                                       long lost,
                                       int failedAt,
                                       TransferResult.FailureReason reason) {
        if (moved <= 0) {
            TransferResult.FailureReason why = reason == TransferResult.FailureReason.NONE
                    ? TransferResult.FailureReason.NO_MOVES
                    : reason;
            return build(cfg, want, TransferResult.Status.FAILED, 0L, lost, failedAt, why);
        }

        if (reason == TransferResult.FailureReason.NONE && moved >= planned) {
            return build(cfg, want, TransferResult.Status.SUCCESS, moved, 0L, -1,
                    TransferResult.FailureReason.NONE);
        }

        return build(cfg, want, TransferResult.Status.PARTIAL, moved, lost, failedAt, reason);
    }

    private static TransferResult build(TransferConfig cfg,
                                        ResourceStack stack,
                                        TransferResult.Status status,
                                        long moved,
                                        long lost,
                                        int failedAt,
                                        TransferResult.FailureReason reason) {
        return new TransferResult(status, stack, cfg, moved,
                reasonText(reason, lost, stack), lost, failedAt, reason);
    }

    private static String reasonText(TransferResult.FailureReason reason,
                                     long lost,
                                     ResourceStack stack) {
        String id = stack == null ? "" : stack.getID();
        return switch (reason) {
            case NONE -> null;
            case NO_MOVES -> "nothing transferred";
            case SRC_EMPTY -> "src cannot provide: " + id;
            case DST_REJECTED -> "dst cannot accept: " + id;
            case ROLLBACK -> "warning: " + lost + " resource lost after extract (rollback failed)";
            case BUDGET -> "cancelled";
        };
    }
}
