package com.github.rtabc.instruction_ae.program.services.transfer;

import java.util.List;

/**
 * A full transfer plan. Every simulate call happened during planning, so execution only moves
 * resources and rolls back; it never asks an endpoint again.
 */
public record TransferPlan(List<Move> moves, long planned) {

    /**
     * Smallest unit of movement. The amount is the part that was proven feasible.
     */
    public record Move(ResourcePort from, ResourcePort to, long amount) {
    }

    public static TransferPlan empty() {
        return new TransferPlan(List.of(), 0L);
    }

    public boolean isEmpty() {
        return moves.isEmpty();
    }
}
