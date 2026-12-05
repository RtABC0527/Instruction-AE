package com.github.rtabc.instruction_ae.program.runtime;

/**
 * Pure timing math for the controller heartbeat.
 *
 * <p>Kept as a static utility so the "is this runtime due now" rule can be tested without
 * Minecraft. The formula is deliberately the same one the block entity used to apply inline:
 * a runtime is due when {@code (gameTime + phase) % 20 == 0}.</p>
 */
public final class TickSchedule {

    public static final int PERIOD_TICKS = 20;

    private TickSchedule() {
    }

    /** Stable per-position phase, so controllers spread over the 20 tick slots. */
    public static int phaseOf(int blockPosHash) {
        return Math.floorMod(blockPosHash, PERIOD_TICKS);
    }

    public static boolean isDue(long gameTime, int phase) {
        return Math.floorMod(gameTime + phase, PERIOD_TICKS) == 0;
    }
}
