package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig.TransferStrategy;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Planning stage: performs every simulate call once and produces a concrete {@link TransferPlan}.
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

        long total = want.getAmount();

        long maxMoves = budget.remainingOperations();
        List<TransferPlan.Move> moves = new ArrayList<>();
        long planned = 0;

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
                    config, budget, random, moves, maxMoves);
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
                             long maxMoves) {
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

            long canGive = source.simulateExtract(want.withAmount(share), config);
            if (canGive <= 0) {
                continue;
            }
            long probe = Math.min(share, canGive);
            long canTake = target.simulateInsert(want.withAmount(probe), config);
            long feasible = Math.min(probe, canTake);
            if (feasible <= 0) {
                continue;
            }

            long batchMax = config.effectiveBatchMax(feasible);
            long left = feasible;
            while (left > 0 && moves.size() < maxMoves) {
                long batch = Math.min(batchMax, left);
                moves.add(new TransferPlan.Move(source, target, batch));
                left -= batch;
                moved += batch;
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
                ? (remaining + endpoints - 1) / endpoints
                : remaining;
    }

    private static List<ResourcePort> ordered(List<ResourcePort> ports, TransferStrategy strategy, Random random) {
        List<ResourcePort> order = new ArrayList<>(ports);
        if (strategy == TransferStrategy.RANDOM) {
            Collections.shuffle(order, random == null ? new Random() : random);
        }
        return order;
    }
}
