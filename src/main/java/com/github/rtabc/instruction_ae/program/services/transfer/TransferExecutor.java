package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.List;

/**
 * Execution stage: follows the plan, rolls back on failure and stops.
 *
 * <p>Every extract is paired with an insert, and what a port reports as not inserted is put
 * back into the source. The part that cannot be put back is counted in {@code lost}. If a target
 * insert throws, its inventory may have changed partially; the executor does not guess and
 * reports {@code UNKNOWN} instead of rolling back blindly.</p>
 */
public final class TransferExecutor {

    private static final Logger LOG = LoggerFactory.getLogger(TransferExecutor.class);

    private TransferExecutor() {
    }

    public static TransferResult execute(TransferPlan plan,
                                         ResourceStack want,
                                         TransferConfig config,
                                         ProgramExecutionBudget budget) {
        if (plan == null) {
            return build(config, want, TransferResult.Status.FAILED, 0L, 0L, -1,
                    TransferResult.FailureReason.NO_MOVES);
        }
        if (plan.isFailed()) {
            return new TransferResult(TransferResult.Status.FAILED, want, config, 0L,
                    plan.error(), 0L, -1, TransferResult.FailureReason.PORT_CONTRACT);
        }
        if (plan.isEmpty()) {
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
            long extracted = move.from().extract(want.withAmount(requested), config);
            if (extracted <= 0) {
                return stop(config, want, moved, plan.planned(), lost, i,
                        TransferResult.FailureReason.SRC_EMPTY);
            }

            // Clamping the *reported* amount does not undo an over-extraction: the source
            // inventory really lost that much. Put the excess back and count what cannot return.
            long excessLost = 0L;
            if (extracted > requested) {
                long excess = extracted - requested;
                long returned = rollbackInsert(move.from(), want, excess, config);
                excessLost = excess - returned;
                lost += excessLost;
                LOG.warn("Source port {} extracted {} for a request of {}; returned {}, lost {}",
                        move.from().describe(), extracted, requested, returned, excessLost);
            }
            long got = Math.min(extracted, requested);

            long rawPut;
            try {
                rawPut = move.to().insert(want.withAmount(got), config);
            } catch (RuntimeException e) {
                // The target may have changed its inventory before throwing. We cannot know
                // how much was inserted, so rolling back the whole got would risk duplication.
                LOG.warn("Insert into {} failed after extracting {} from {}; target state is unknown",
                        move.to().describe(), got, move.from().describe(), e);
                return stop(config, want, moved, plan.planned(), lost, i,
                        TransferResult.FailureReason.UNKNOWN);
            }
            boolean targetContractBroken = rawPut < 0 || rawPut > got;
            if (targetContractBroken) {
                LOG.warn("Target port {} returned {} for a request of {}",
                        move.to().describe(), rawPut, got);
            }
            long put = Math.min(Math.max(rawPut, 0L), got);
            moved += put;

            if (put < got) {
                long excess = got - put;
                long returned = rollbackInsert(move.from(), want, excess, config);
                lost += excess - returned;
                TransferResult.FailureReason reason =
                        (excessLost > 0 || targetContractBroken)
                                ? TransferResult.FailureReason.PORT_CONTRACT
                                : put == 0
                                ? TransferResult.FailureReason.DST_REJECTED
                                : TransferResult.FailureReason.ROLLBACK;
                return stop(config, want, moved, plan.planned(), lost, i, reason);
            }

            if (excessLost > 0 || targetContractBroken) {
                // The move itself is complete, but a port broke its contract. Stop here rather
                // than run further moves on top of an unknown inventory change.
                return stop(config, want, moved, plan.planned(), lost, i,
                        TransferResult.FailureReason.PORT_CONTRACT);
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
            if (lost > 0) {
                return build(cfg, want, TransferResult.Status.PARTIAL, moved, lost, failedAt,
                        TransferResult.FailureReason.PORT_CONTRACT);
            }
            return build(cfg, want, TransferResult.Status.SUCCESS, moved, 0L, -1,
                    TransferResult.FailureReason.NONE);
        }

        return build(cfg, want, TransferResult.Status.PARTIAL, moved, lost, failedAt, reason);
    }

    /**
     * Inserts a previously extracted amount back into its source and clamps the reported result.
     *
     * @return the amount actually returned, never more than {@code amount}
     */
    private static long rollbackInsert(ResourcePort port,
                                       ResourceStack want,
                                       long amount,
                                       TransferConfig config) {
        if (amount <= 0) {
            return 0L;
        }
        long returned;
        try {
            returned = port.rollbackInsert(want.withAmount(amount), config);
        } catch (RuntimeException e) {
            LOG.warn("Rollback of {} {} failed: {}", amount, want.getID(), e.getMessage());
            return 0L;
        }
        if (returned < 0 || returned > amount) {
            LOG.warn("Rollback port {} returned {} for a request of {}",
                    port.describe(), returned, amount);
        }
        return Math.min(Math.max(returned, 0L), amount);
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
            case PORT_CONTRACT -> lost > 0
                    ? "warning: port contract violated; " + lost + " resource lost"
                    : "port contract violated";
            case UNKNOWN -> "target insert failed; resource state is unknown";
        };
    }
}
