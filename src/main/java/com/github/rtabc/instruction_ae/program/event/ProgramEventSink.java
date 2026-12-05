package com.github.rtabc.instruction_ae.program.event;

import java.util.Set;

/**
 * A consumer of events: something that owns an {@link EventQueue} and declares which topics
 * it cares about.
 *
 * <p>Kept separate from {@code ProgramRuntime} so the bus can be tested without Minecraft.</p>
 */
public interface ProgramEventSink {

    Set<String> subscribedTopics();

    EventQueue queue();
}
