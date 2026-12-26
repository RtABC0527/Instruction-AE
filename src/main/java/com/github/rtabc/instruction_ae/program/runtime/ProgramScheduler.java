package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.program.event.EventBus;
import com.github.rtabc.instruction_ae.program.event.ProgramTickEvent;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The one and only place that decides "some controller may run now".
 *
 * <p>Replaces the per-block-entity ticker: instead of 20 blocks each doing their own phase
 * arithmetic, the scheduler walks the registry once per server tick, publishes a
 * {@link ProgramTickEvent} to runtimes that are due, and drains their queues.</p>
 *
 * <p>Script work is bounded twice: one runtime gets at most
 * {@link #MAX_DISPATCHES_PER_RUNTIME} events per pass, and all runtimes share a
 * {@link #TICK_SCRIPT_BUDGET_NANOS} budget for the tick (40 ms, 10 ms under a full 50 ms tick).
 * Once the budget is gone, remaining events stay queued. The starting point rotates each pass so
 * a busy controller cannot permanently push others out.</p>
 */
@Mod.EventBusSubscriber(modid = InstructionAE.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProgramScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramScheduler.class);

    /** Soft budget used for logging. */
    private static final long TICK_WARN_NANOS = 20_000_000L;
    /**
     * Total time all runtimes may spend in script dispatch during one server tick. A full tick
     * is 50 ms, so this leaves 10 ms for the rest of the server.
     */
    private static final long TICK_SCRIPT_BUDGET_NANOS = 40_000_000L;
    /** Events one runtime may have dispatched in a single scheduler pass. */
    private static final int MAX_DISPATCHES_PER_RUNTIME = 8;
    private static final long WARN_COOLDOWN_TICKS = 200L;

    /** Where the round-robin pass starts next time, per dimension. */
    private static final Map<ResourceKey<Level>, Integer> NEXT_RUNTIME = new HashMap<>();

    /** Starting index in the per-tick dimension list, so no dimension starves the others. */
    private static int nextLevelIndex;

    private static long lastWarnTick = Long.MIN_VALUE;
    private static long lastTickNanos;
    private static int lastDispatchCount;

    private ProgramScheduler() {
    }

    @SubscribeEvent
    public static void onServerTick(TickEvent.ServerTickEvent event) {
        if (event.phase != TickEvent.Phase.END) {
            return;
        }

        MinecraftServer server = ServerLifecycleHooks.getCurrentServer();
        if (server == null) {
            return;
        }

        long start = System.nanoTime();
        int dispatched = 0;

        List<ServerLevel> levels = new ArrayList<>();
        for (ServerLevel level : server.getAllLevels()) {
            levels.add(level);
        }
        if (levels.isEmpty()) {
            nextLevelIndex = 0;
        } else {
            int size = levels.size();
            int startIndex = Math.floorMod(nextLevelIndex, size);
            int processed = 0;
            for (int i = 0; i < size; i++) {
                if (scriptBudgetExhausted(start)) {
                    break;
                }
                dispatched += tickLevel(levels.get((startIndex + i) % size), start);
                processed++;
            }
            nextLevelIndex = (startIndex + processed) % size;
        }

        long elapsed = System.nanoTime() - start;
        lastTickNanos = elapsed;
        lastDispatchCount = dispatched;

        if (elapsed > TICK_WARN_NANOS) {
            long gameTime = server.overworld().getGameTime();
            if (gameTime - lastWarnTick >= WARN_COOLDOWN_TICKS) {
                lastWarnTick = gameTime;
                LOG.warn("Program tick took {} ms ({} dispatches)", elapsed / 1_000_000L, dispatched);
            }
        }
    }

    private static int tickLevel(ServerLevel level, long startNanos) {
        long gameTime = level.getGameTime();
        int dispatched = 0;

        List<ProgramRuntime> runtimes = new ArrayList<>(ProgramRuntimeRegistry.all(level));
        ResourceKey<Level> dimension = level.dimension();
        if (runtimes.isEmpty()) {
            NEXT_RUNTIME.remove(dimension);
            return 0;
        }

        int size = runtimes.size();
        int start = Math.floorMod(NEXT_RUNTIME.getOrDefault(dimension, 0), size);
        int processed = 0;

        for (int i = 0; i < size; i++) {
            if (scriptBudgetExhausted(startNanos)) {
                break;
            }

            ProgramRuntime runtime = runtimes.get((start + i) % size);

            if (runtime.host().isRemoved()) {
                ProgramRuntimeRegistry.unregister(runtime.host());
                processed++;
                continue;
            }

            // Same gate the old tick method applied: no channel/power or no program, no run.
            if (!runtime.isRunnable()) {
                // Ticks are stale while idle, but future one-shot events must survive.
                runtime.queue().clearTopic(ProgramTickEvent.TOPIC);
                processed++;
                continue;
            }

            runtime.beginSchedulerPass();
            if (runtime.isDue(gameTime)) {
                EventBus.get().publish(runtime, new ProgramTickEvent(gameTime, runtime.nextSequence()));
            }

            // One event at a time, so the shared budget is checked between events.
            int handled = 0;
            while (handled < MAX_DISPATCHES_PER_RUNTIME
                    && !runtime.isPowerBlocked()
                    && !runtime.queue().isEmpty()
                    && !scriptBudgetExhausted(startNanos)) {
                dispatched += runtime.drain(1);
                handled++;
            }
            processed++;
        }

        NEXT_RUNTIME.put(dimension, (start + processed) % size);
        return dispatched;
    }

    /** Elapsed-time check, immune to the wrap-around of absolute nanoTime deadlines. */
    private static boolean scriptBudgetExhausted(long startNanos) {
        return System.nanoTime() - startNanos >= TICK_SCRIPT_BUDGET_NANOS;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ProgramRuntimeRegistry.clearLevel(level.dimension());
            NEXT_RUNTIME.remove(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ProgramRuntimeRegistry.clearAll();
        NEXT_RUNTIME.clear();
        nextLevelIndex = 0;
        EventBus.get().clear();
    }

    /** Duration of the last scheduler pass, for diagnostics. */
    public static long lastTickNanos() {
        return lastTickNanos;
    }

    /** Programs executed in the last scheduler pass, for diagnostics. */
    public static int lastDispatchCount() {
        return lastDispatchCount;
    }
}
