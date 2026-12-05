package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.program.event.EventQueue;
import com.github.rtabc.instruction_ae.program.event.ProgramEvent;
import com.github.rtabc.instruction_ae.program.event.ProgramEventSink;
import com.github.rtabc.instruction_ae.program.event.ProgramTickEvent;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
import com.github.rtabc.instruction_ae.program.services.program.ProgramSession;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContextImpl;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Execution state of one controller.
 *
 * <p>A controller owns exactly one {@link ProgramSession}. The program is evaluated once when
 * the session is opened; everything after that is a reaction to events. There is no
 * "re-run the whole program every tick" path: a program that never registers a handler simply
 * runs once and then waits.</p>
 *
 * <p>A session is rebuilt when the program text changes (revision bump), when it was
 * interrupted, or after the controller was reloaded.</p>
 */
public final class ProgramRuntime implements ProgramEventSink {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramRuntime.class);
    private static final Set<String> TOPICS = Set.of(ProgramTickEvent.TOPIC);

    private final InstructionLogisticsControllerBlockEntity blockEntity;
    private final int phase;
    private final EventQueue queue = new EventQueue();
    private long sequence;

    private ProgramSession session;
    private int sessionRevision = -1;
    private boolean prepared;

    ProgramRuntime(InstructionLogisticsControllerBlockEntity blockEntity) {
        this.blockEntity = blockEntity;
        this.phase = TickSchedule.phaseOf(blockEntity.getBlockPos().hashCode());
    }

    public InstructionLogisticsControllerBlockEntity blockEntity() {
        return blockEntity;
    }

    @Override
    public Set<String> subscribedTopics() {
        return TOPICS;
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
        return blockEntity.isGridActive() && blockEntity.isProgramValid();
    }

    /**
     * Handles one event.
     *
     * <p>Only {@code tick} currently reaches a session. Future topics will be delivered the
     * same way; the program decides what to do with them through its handlers.</p>
     */
    public void dispatch(ProgramEvent event) {
        if (!ProgramTickEvent.TOPIC.equals(event.topic())) {
            return;
        }
        runTick(event);
    }

    private void runTick(ProgramEvent event) {
        if (!blockEntity.isGridActive() || !blockEntity.isProgramValid()) {
            return;
        }

        ensureSession();
        if (session == null) {
            return;
        }

        try {
            blockEntity.getBudget().reset();
            session.dispatch(context(), event);
        } catch (ProgramException e) {
            LOG.info(e.getMessage());
        }

        blockEntity.setChanged();
    }

    /**
     * Opens the session for the current program revision, at most once per revision.
     *
     * <p>Failures are remembered: a broken program must not be re-evaluated on every tick,
     * which would be the old "run again every tick" behaviour coming back through the back
     * door.</p>
     */
    private void ensureSession() {
        int revision = blockEntity.getProgramRevision();
        if (prepared && revision == sessionRevision && (session == null || session.isUsable())) {
            return;
        }

        closeSession();
        sessionRevision = revision;
        prepared = true;

        ProgramLanguage language = ProgramLangRegistries.byId(blockEntity.programLang);
        if (language == null) {
            return;
        }

        try {
            session = language.openSession(blockEntity.programText, this::context);
            if (!session.isStateful()) {
                LOG.info("Program at {} registered no event handlers: it runs once at startup and"
                        + " then waits for events.", blockEntity.getBlockPos());
            }
        } catch (ProgramException | RuntimeException e) {
            session = null;
            LOG.info("Program setup failed at {}: {}", blockEntity.getBlockPos(), e.getMessage());
        }
    }

    private ProgramContext context() {
        return new ProgramContextImpl<>(
                blockEntity,
                blockEntity.labels,
                blockEntity.getOwnerPlayer(),
                blockEntity.getBudget());
    }

    private void closeSession() {
        if (session != null) {
            session.close();
            session = null;
        }
    }

    /** Releases the session; called when the controller is removed. */
    public void close() {
        closeSession();
        prepared = false;
        sessionRevision = -1;
        queue.clear();
    }

    /** Drains the queue. Returns the number of events dispatched. */
    public int drain() {
        int dispatched = 0;
        ProgramEvent event;
        while ((event = queue.poll()) != null) {
            dispatch(event);
            dispatched++;
        }
        return dispatched;
    }
}
