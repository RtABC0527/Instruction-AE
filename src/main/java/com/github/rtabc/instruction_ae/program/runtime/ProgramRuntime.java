package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.program.event.EventQueue;
import com.github.rtabc.instruction_ae.program.event.ProgramEvent;
import com.github.rtabc.instruction_ae.program.event.ProgramEventSink;
import com.github.rtabc.instruction_ae.program.event.ProgramTickEvent;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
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
 * <p>P0 keeps the exact semantics of the old {@code BlockEntity#tick}: same period, same
 * gate, same exception handling, same {@code setChanged()} call. Nothing else is added.</p>
 */
public final class ProgramRuntime implements ProgramEventSink {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramRuntime.class);
    private static final Set<String> TOPICS = Set.of(ProgramTickEvent.TOPIC);

    private final InstructionLogisticsControllerBlockEntity blockEntity;
    private final int phase;
    private final EventQueue queue = new EventQueue();
    private long sequence;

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
     * Runs the program once. Exceptions are logged, never rethrown, so one broken controller
     * cannot take down the scheduler loop.
     */
    public void dispatch(ProgramEvent event) {
        ProgramExecutor executor = blockEntity.getCachedProgramExecutor();
        if (executor == null) {
            return;
        }

        try {
            executor.execute(new ProgramContextImpl<>(
                    blockEntity,
                    blockEntity.labels,
                    blockEntity.getOwnerPlayer(),
                    blockEntity.getBudget()));
        } catch (ProgramException e) {
            LOG.info(e.getMessage());
        }

        blockEntity.setChanged();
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
