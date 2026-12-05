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
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;

/**
 * Execution state of one controller.
 *
 * <p>Everything the scheduler needs to know about a controller lives here: when it is due,
 * whether it may run, and what to do with an event. The block entity stays a passive data
 * holder.</p>
 *
 * <p>Two execution modes coexist:</p>
 * <ul>
 *   <li>{@code STATEFUL} — the program registered handlers through {@code API.on} while being
 *       set up, so one Graal context is kept alive and only handlers run per event.</li>
 *   <li>{@code LEGACY} — no registration happened, so the whole program is re-evaluated in a
 *       fresh context per tick, exactly like before P2.</li>
 * </ul>
 *
 * <p>The mode is decided by a single probe run, never by guessing from the source text: a
 * false "stateful" would silently stop old programs from running.</p>
 */
public final class ProgramRuntime implements ProgramEventSink {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramRuntime.class);
    private static final Set<String> TOPICS = Set.of(ProgramTickEvent.TOPIC);

    private enum Mode {
        /** No tick has run yet, or the program changed. */
        UNDECIDED,
        /** Persistent context, only handlers run. */
        STATEFUL,
        /** Fresh context and full re-evaluation per tick. */
        LEGACY
    }

    private final InstructionLogisticsControllerBlockEntity blockEntity;
    private final int phase;
    private final EventQueue queue = new EventQueue();
    private long sequence;

    private Mode mode = Mode.UNDECIDED;
    private ProgramSession session;
    private ProgramExecutor sessionExecutor;
    private boolean skipLegacyRun;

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

    /**
     * The old tick gate: no grid power or no compiled program means "do not run".
     */
    public boolean isRunnable() {
        return blockEntity.isGridActive() && blockEntity.getCachedProgramExecutor() != null;
    }

    /**
     * Handles one event.
     *
     * <p>Only {@code tick} means "run the program". Every other topic is a notification about
     * the controller itself; until they have handlers, running the script for them would
     * silently multiply its execution rate.</p>
     */
    public void dispatch(ProgramEvent event) {
        if (!ProgramTickEvent.TOPIC.equals(event.topic())) {
            return;
        }
        runTick(event);
    }

    private void runTick(ProgramEvent event) {
        ProgramExecutor executor = blockEntity.getCachedProgramExecutor();
        if (executor == null || !blockEntity.isGridActive()) {
            return;
        }

        // Stale session: the program item changed, or the context was interrupted.
        if (session != null && (sessionExecutor != executor || !session.isUsable())) {
            closeSession();
        }

        if (mode == Mode.UNDECIDED) {
            resolveMode(executor);
        }

        try {
            if (mode == Mode.STATEFUL && session != null) {
                blockEntity.getBudget().reset();
                session.dispatch(context(), event);
            } else if (skipLegacyRun) {
                // The probe execution already counted as this tick's run.
                skipLegacyRun = false;
            } else {
                blockEntity.getBudget().reset();
                executor.execute(context());
            }
        } catch (ProgramException e) {
            LOG.info(e.getMessage());
        }

        blockEntity.setChanged();
    }

    /**
     * Single probe run: evaluate the program once. If it registered handlers we keep that
     * context, otherwise we fall back to legacy mode and count the probe as the first run.
     */
    private void resolveMode(ProgramExecutor executor) {
        ProgramLanguage language = ProgramLangRegistries.byId(blockEntity.programLang);
        if (language == null) {
            mode = Mode.LEGACY;
            return;
        }

        try {
            ProgramSession opened = language.openSession(blockEntity.programText, this::context);
            if (opened.isStateful()) {
                session = opened;
                sessionExecutor = executor;
                mode = Mode.STATEFUL;
            } else {
                opened.close();
                mode = Mode.LEGACY;
                skipLegacyRun = true;
            }
        } catch (ProgramException | RuntimeException e) {
            LOG.info("Event mode unavailable, falling back to legacy execution: {}", e.getMessage());
            mode = Mode.LEGACY;
            skipLegacyRun = true;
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
        sessionExecutor = null;
        mode = Mode.UNDECIDED;
        skipLegacyRun = false;
    }

    /** Releases the persistent context; called when the controller is removed. */
    public void close() {
        closeSession();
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
