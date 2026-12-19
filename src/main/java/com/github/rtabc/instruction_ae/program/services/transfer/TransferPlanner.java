package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig.TransferStrategy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import java.util.Random;

/**
 * Planning stage: performs every simulate call once and produces a concrete {@link TransferPlan}.
 *
 * <p>Every endpoint is simulated against the live world, which does not know about the moves
 * planned so far. The planner therefore keeps its own reservation per port and subtracts it
 * from each simulation result: without it, two targets would each be promised the whole stock
 * of one source, and two sources would each be promised the whole free space of one target.</p>
 *
 * <p>Budget: the number of Moves never exceeds
 * {@link ProgramExecutionBudget#remainingOperations()}. When it would, the plan is truncated
 * (move less) instead of failing the whole transfer. Planning itself never throws a budget
 * exception.</p>
 */
public final class TransferPlanner {

    private TransferPlanner() {
    }

    public static TransferPlan plan(ResourceStack want,
                                    List<ResourcePort> sources,
                                    List<ResourcePort> targets,
                                    TransferConfig config,
                                    ProgramExecutionBudget budget,
                                    Random random) {
        if (want == null || want.isEmpty() || sources.isEmpty() || targets.isEmpty()) {
            return TransferPlan.empty();
        }

        long total = want.amount();

        long maxMoves = budget.remainingOperations();
        List<TransferPlan.Move> moves = new ArrayList<>();
        long planned = 0;

        // What this plan has already claimed from each port, so a second pass cannot claim it again.
        Map<ResourcePort, Long> reservedOut = new IdentityHashMap<>();
        Map<ResourcePort, Long> reservedIn = new IdentityHashMap<>();

        List<ResourcePort> targetOrder = ordered(targets, config.getStrategy(), random);
        for (int i = 0; i < targetOrder.size() && planned < total; i++) {
            if (moves.size() >= maxMoves || budget.remainingMillis() <= 0) {
                break;
            }
            long share = share(config.getStrategy(), total - planned, targetOrder.size() - i);
            if (share <= 0) {
                continue;
            }
            planned += pull(want, sources, targetOrder.get(i), share,
                    config, budget, random, moves, maxMoves, reservedOut, reservedIn);
        }

        return new TransferPlan(List.copyOf(moves), planned);
    }

    /**
     * Pulls from several sources into one target and returns how much was planned.
     */
    private static long pull(ResourceStack want,
                             List<ResourcePort> sources,
                             ResourcePort target,
                             long wantAmount,
                             TransferConfig config,
                             ProgramExecutionBudget budget,
                             Random random,
                             List<TransferPlan.Move> moves,
                             long maxMoves,
                             Map<ResourcePort, Long> reservedOut,
                             Map<ResourcePort, Long> reservedIn) {
        long moved = 0;
        List<ResourcePort> sourceOrder = ordered(sources, config.getStrategy(), random);

        for (int i = 0; i < sourceOrder.size() && moved < wantAmount; i++) {
            if (moves.size() >= maxMoves || budget.remainingMillis() <= 0) {
                return moved;
            }

            long share = share(config.getStrategy(), wantAmount - moved, sourceOrder.size() - i);
            if (share <= 0) {
                continue;
            }

            ResourcePort source = sourceOrder.get(i);
            if (source == target) {
                // Extracting and inserting into the same handler would double-count its stock.
                continue;
            }

            long alreadyOut = reservedOut.getOrDefault(source, 0L);
            // Simulate for "what we still want" plus "what this plan already took", then subtract.
            long available = source.simulateExtract(want.withAmount(addSaturated(share, alreadyOut)), config);
            long canGive = Math.max(0L, available - alreadyOut);
            if (canGive <= 0) {
                continue;
            }

            long probe = Math.min(share, canGive);
            long alreadyIn = reservedIn.getOrDefault(target, 0L);
            // Simulate for "what we still want" plus "what this plan already put there", then
            // subtract. simulateInsert returns what fits in this request, so asking for only
            // the remainder would make the earlier reservation look like missing capacity.
            long free = target.simulateInsert(want.withAmount(addSaturated(probe, alreadyIn)), config);
            long canTake = Math.max(0L, free - alreadyIn);
            long feasible = Math.min(probe, canTake);
            if (feasible <= 0) {
                continue;
            }

            long batchMax = config.effectiveBatchMax(feasible);
            long left = feasible;
            long before = moved;
            while (left > 0 && moves.size() < maxMoves) {
                long batch = Math.min(batchMax, left);
                moves.add(new TransferPlan.Move(source, target, batch));
                left -= batch;
                moved += batch;
            }

            // Reserve what actually became Moves, not what was merely feasible: a truncated
            // plan must not keep claiming resources it never used.
            long taken = moved - before;
            if (taken > 0) {
                reservedOut.merge(source, taken, TransferPlanner::addSaturated);
                reservedIn.merge(target, taken, TransferPlanner::addSaturated);
            }
        }
        return moved;
    }

    /**
     * Share for the current endpoint: AVERAGE splits evenly (rounded up), PRIORITY and RANDOM
     * take as much as possible and let the following endpoints cover the rest.
     */
    private static long share(TransferStrategy strategy, long remaining, int endpoints) {
        if (remaining <= 0 || endpoints <= 0) {
            return 0L;
        }
        return strategy == TransferStrategy.AVERAGE
                ? ceilDiv(remaining, endpoints)
                : remaining;
    }

    /** Ceiling division without adding {@code endpoints - 1}, which can overflow a long. */
    private static long ceilDiv(long value, int divisor) {
        long quotient = value / divisor;
        return value % divisor == 0 ? quotient : quotient + 1;
    }

    /** Saturating add, so a huge request cannot wrap the probe amount around to a negative. */
    private static long addSaturated(long left, long right) {
        if (right <= 0) {
            return left;
        }
        return left > Long.MAX_VALUE - right ? Long.MAX_VALUE : left + right;
    }

    private static List<ResourcePort> ordered(List<ResourcePort> ports, TransferStrategy strategy, Random random) {
        List<ResourcePort> order = new ArrayList<>(ports);
        if (strategy == TransferStrategy.RANDOM) {
            Collections.shuffle(order, random == null ? new Random() : random);
        }
        return order;
    }
}
