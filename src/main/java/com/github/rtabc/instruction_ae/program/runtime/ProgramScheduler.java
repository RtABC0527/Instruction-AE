package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.program.event.EventBus;
import com.github.rtabc.instruction_ae.program.event.ProgramTickEvent;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraftforge.event.TickEvent;
import net.minecraftforge.event.level.LevelEvent;
import net.minecraftforge.event.server.ServerStoppingEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.server.ServerLifecycleHooks;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The one and only place that decides "some controller may run now".
 *
 * <p>Replaces the per-block-entity ticker: instead of 20 blocks each doing their own phase
 * arithmetic, the scheduler walks the registry once per server tick, publishes a
 * {@link ProgramTickEvent} to runtimes that are due, and drains their queues.</p>
 *
 * <p>P0 measures but never cuts: the documented per-runtime slice is not enforced yet, because
 * a script that legitimately takes 6 ms would be truncated and the "identical to the old
 * behaviour" goal would be lost.</p>
 */
@Mod.EventBusSubscriber(modid = InstructionAE.MODID, bus = Mod.EventBusSubscriber.Bus.FORGE)
public final class ProgramScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramScheduler.class);

    /** Soft budget used for logging only in P0. */
    private static final long TICK_WARN_NANOS = 20_000_000L;
    private static final long WARN_COOLDOWN_TICKS = 200L;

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

        for (ServerLevel level : server.getAllLevels()) {
            dispatched += tickLevel(level);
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

    private static int tickLevel(ServerLevel level) {
        long gameTime = level.getGameTime();
        int dispatched = 0;

        for (ProgramRuntime runtime : ProgramRuntimeRegistry.all(level)) {
            if (runtime.blockEntity().isRemoved()) {
                ProgramRuntimeRegistry.unregister(runtime.blockEntity());
                continue;
            }

            // Same gate the old tick method applied: no channel/power or no program, no run.
            if (!runtime.isRunnable()) {
                // Stale ticks are meaningless once the runtime is idle again.
                runtime.queue().clear();
                continue;
            }

            if (runtime.isDue(gameTime)) {
                EventBus.get().publish(runtime, new ProgramTickEvent(gameTime, runtime.nextSequence()));
            }

            dispatched += runtime.drain();
        }

        return dispatched;
    }

    @SubscribeEvent
    public static void onLevelUnload(LevelEvent.Unload event) {
        if (event.getLevel() instanceof ServerLevel level) {
            ProgramRuntimeRegistry.clearLevel(level.dimension());
        }
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        ProgramRuntimeRegistry.clearAll();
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
