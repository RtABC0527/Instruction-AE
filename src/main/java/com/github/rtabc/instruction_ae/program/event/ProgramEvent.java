package com.github.rtabc.instruction_ae.program.event;

/**
 * One thing that happened to a single controller runtime.
 *
 * <p>Events are immutable and carry only the minimum information needed to describe what
 * changed; they never carry snapshots of world state.</p>
 */
public sealed interface ProgramEvent permits ProgramTickEvent {

    /** Topic this event is delivered under, e.g. {@code "tick"}. */
    String topic();

    /** Server game time at the moment the event was created. */
    long gameTime();

    /** Per-runtime counter, used only for local ordering. Never compared across runtimes. */
    long sequence();
}
