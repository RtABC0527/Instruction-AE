package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.blockentity.ProgramHost;
import com.github.rtabc.instruction_ae.program.event.*;
import com.github.rtabc.instruction_ae.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.execute.ProgramContextImpl;
import com.github.rtabc.instruction_ae.program.langs.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.langs.ProgramLanguage;
import com.github.rtabc.instruction_ae.program.langs.ProgramSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.HashSet;
import java.util.Set;

/**
 * Execution state of one program host.
 *
 * <p>A host owns exactly one {@link ProgramSession}. The program is evaluated once when
 * the session is opened; everything after that is a reaction to events. There is no
 * "re-run the whole program every tick" path: a program that never registers a handler simply
 * runs once and then waits.</p>
 *
 * <p>A session is rebuilt when the program text changes (revision bump), when it was
 * interrupted, or after the host was reloaded.</p>
 */
public final class ProgramRuntime implements ProgramEventSink {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramRuntime.class);

    private final ProgramHost host;
    private final int phase;
    private final EventQueue queue = new EventQueue();
    private long sequence;

    private ProgramSession session;
    private int sessionRevision = -1;
    private boolean prepared;
    private boolean powerBlocked;

    /**
     * What this runtime is subscribed to right now.
     *
     * <p>{@code tick} is always included: it is the heartbeat that opens the session in the
     * first place, so it cannot depend on a handler the session has not registered yet.</p>
     */
    private Set<String> subscribedTopics = Set.of(ProgramTickEvent.TOPIC);

    ProgramRuntime(ProgramHost host) {
        this.host = host;
        this.phase = TickSchedule.phaseOf(host.getBlockPos().hashCode());
    }

    public ProgramHost host() {
        return host;
    }

    @Override
    public Set<String> subscribedTopics() {
        return subscribedTopics;
    }

    @Override
    public EventQueue queue() {
        return queue;
    }

    public long nextSequence() {
        return ++sequence;
    }

    public boolean isDue(long gameTime) {
        return TickSchedule.isDue(gameTime, phase);
    }

    /** No grid power or no parseable program means "do not run". */
    public boolean isRunnable() {
        return host.isGridActive() && host.isProgramValid();
    }

    /**
     * Handles one event.
     *
     * <p>Every topic is delivered the same way; the program decides what to do with it
     * through its handlers. The scheduler and the individual event sources decide <em>when</em>
     * to publish, so this method must not apply the tick phase to other topics.</p>
     */
    public void dispatch(ProgramEvent event) {
        if (!host.isGridActive() || !host.isProgramValid()) {
            return;
        }

        ensureSession();
        if (session == null) {
            return;
        }

        // The heartbeat keeps the session open, but an event for a topic without a handler is
        // not "running". Languages that do not report their topics fall back to isStateful().
        Set<String> handledTopics = session.subscribedTopics();
        if (handledTopics.isEmpty()) {
            if (!session.isStateful()) {
                return;
            }
        } else if (!handledTopics.contains(event.topic())) {
            return;
        }
        if (!host.consumeExecutionPower()) {
            // Do not lose a one-shot event just because the controller cannot pay right now.
            // The scheduler stops this runtime for the current pass and retries next tick.
            queue.offer(event);
            powerBlocked = true;
            return;
        }
        powerBlocked = false;

        try {
            host.getBudget().reset();
            session.dispatch(context(), event);
        } catch (ProgramException | RuntimeException e) {
            LOG.warn("Program at {} {} (rev {}, topic '{}') failed with {}: {}",
                    dimension(), host.getBlockPos(), host.getProgramRevision(), event.topic(),
                    e.getClass().getSimpleName(), e.getMessage());
        }

        // Handlers may have been registered or removed while dispatching.
        refreshSubscriptions();
    }

    /**
     * Opens the session for the current program revision, at most once per revision.
     *
     * <p>Failures are remembered: a broken program must not be re-evaluated on every tick,
     * which would be the old "run again every tick" behaviour coming back through the back
     * door.</p>
     */
    private void ensureSession() {
        int revision = host.getProgramRevision();
        if (prepared && revision == sessionRevision && (session == null || session.isUsable())) {
            return;
        }

        closeSession();
        sessionRevision = revision;
        prepared = true;

        ProgramLanguage language = ProgramLangRegistries.byId(host.getProgramLang());
        if (language == null) {
            return;
        }

        try {
            session = language.openSession(host.getProgramText(), this::context);
            if (!session.isStateful()) {
                LOG.info("Program at {} registered no event handlers: it runs once at startup and"
                        + " then waits for events.", host.getBlockPos());
            }
        } catch (ProgramException | RuntimeException e) {
            session = null;
            LOG.warn("Program setup failed at {} {} (rev {}, {}): {}",
                    dimension(), host.getBlockPos(), host.getProgramRevision(),
                    e.getClass().getSimpleName(), e.getMessage());
        }

        refreshSubscriptions();
    }

    /**
     * Re-reads the topics the session asked for and tells the bus when they changed.
     *
     * <p>Called after opening a session and after every dispatch, because a handler may call
     * {@code API.on} or {@code API.off} at runtime.</p>
     */
    private void refreshSubscriptions() {
        Set<String> topics;
        if (session == null) {
            topics = Set.of(ProgramTickEvent.TOPIC);
        } else {
            Set<String> merged = new HashSet<>(session.subscribedTopics());
            merged.add(ProgramTickEvent.TOPIC);
            topics = Set.copyOf(merged);
        }

        if (!topics.equals(subscribedTopics)) {
            subscribedTopics = topics;
            EventBus.get().subscribe(this);
        }
    }

    private ProgramContext context() {
        return new ProgramContextImpl(host);
    }

    private String dimension() {
        return host.getLevel() == null ? "<unloaded>" : host.getLevel().dimension().location().toString();
    }

    private void closeSession() {
        if (session != null) {
            session.close();
            session = null;
        }
        refreshSubscriptions();
    }

    /** Releases the session; called when the controller is removed. */
    public void close() {
        closeSession();
        prepared = false;
        sessionRevision = -1;
        queue.clear();
        // closeSession() re-aligns the subscription; a closed runtime must not stay on the bus.
        EventBus.get().unsubscribe(this);
    }

    /** Clears the per-pass power flag before the scheduler tries this runtime again. */
    public void beginSchedulerPass() {
        powerBlocked = false;
    }

    /** True when this runtime must stop draining because it could not pay for the next event. */
    public boolean isPowerBlocked() {
        return powerBlocked;
    }

    /** Drains the queue. Returns the number of events dispatched. */
    public int drain() {
        return drain(Integer.MAX_VALUE);
    }

    /**
     * Drains at most {@code maxEvents} events; the rest stay queued for the next scheduler pass.
     *
     * @return the number of events dispatched
     */
    public int drain(int maxEvents) {
        int dispatched = 0;
        ProgramEvent event;
        while (dispatched < maxEvents && !powerBlocked && (event = queue.poll()) != null) {
            dispatch(event);
            dispatched++;
        }
        return dispatched;
    }
}
