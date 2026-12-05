package com.github.rtabc.instruction_ae.program.event;

/**
 * The periodic heartbeat of a runtime.
 *
 * <p>It does not mean "run the program": it means "the scheduler reached this runtime's
 * phase". What the script does with it is decided by the script itself.</p>
 */
public record ProgramTickEvent(long gameTime, long sequence) implements ProgramEvent {

    public static final String TOPIC = "tick";

    @Override
    public String topic() {
        return TOPIC;
    }
}
