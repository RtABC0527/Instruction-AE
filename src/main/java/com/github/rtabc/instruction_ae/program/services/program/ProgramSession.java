package com.github.rtabc.instruction_ae.program.services.program;

import com.github.rtabc.instruction_ae.program.event.ProgramEvent;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;

import java.util.Set;

/**
 * A long-lived program instance that keeps its own state and receives events.
 *
 * <p>The runtime keeps exactly one session per controller. A program is evaluated once when the
 * session is opened and then only reacts to events.</p>
 */
public interface ProgramSession extends AutoCloseable {

    /**
     * True when the program registered at least one handler while being set up.
     *
     * <p>This is how the runtime decides between event mode and the legacy "run the whole
     * program again every tick" mode. The probe must be conservative: no registration means
     * legacy, no guessing.</p>
     */
    boolean isStateful();

    /**
     * Delivers one event to the handlers registered for its topic.
     *
     * @param context fresh context for this dispatch, carrying the current budget
     */
    void dispatch(ProgramContext context, ProgramEvent event) throws ProgramException;

    /**
     * Topics the program registered handlers for. The runtime subscribes to exactly these;
     * an event nobody asked for must never enter the queue.
     */
    default Set<String> subscribedTopics() {
        return Set.of();
    }

    /**
     * False once the session can no longer dispatch, e.g. after its context was interrupted.
     * The runtime drops such a session and rebuilds it on the next tick.
     */
    default boolean isUsable() {
        return true;
    }

    @Override
    void close();
}
