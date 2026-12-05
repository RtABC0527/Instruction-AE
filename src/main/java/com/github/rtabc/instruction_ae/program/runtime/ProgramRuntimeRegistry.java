package com.github.rtabc.instruction_ae.program.runtime;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.program.event.EventBus;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.Level;

import java.util.Collection;
import java.util.HashMap;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Every live {@link ProgramRuntime}, grouped by dimension.
 *
 * <p>Only server-side block entities are registered, so the client never pays for this.
 * Register/unregister are idempotent: chunk reloads call {@code onLoad} again with a fresh
 * block entity instance, which simply replaces the old runtime.</p>
 *
 * <p>Server thread only, no locking.</p>
 */
public final class ProgramRuntimeRegistry {

    private static final Map<ResourceKey<Level>, Map<BlockPos, ProgramRuntime>> BY_DIMENSION =
            new HashMap<>();

    private ProgramRuntimeRegistry() {
    }

    /**
     * Registers the runtime of a controller, replacing any stale entry at the same position.
     *
     * @return the new runtime, or null on the client side
     */
    public static ProgramRuntime register(InstructionLogisticsControllerBlockEntity blockEntity) {
        if (!(blockEntity.getLevel() instanceof ServerLevel level)) {
            return null;
        }

        BlockPos pos = blockEntity.getBlockPos().immutable();
        ProgramRuntime runtime = new ProgramRuntime(blockEntity);

        Map<BlockPos, ProgramRuntime> runtimes =
                BY_DIMENSION.computeIfAbsent(level.dimension(), key -> new LinkedHashMap<>());

        ProgramRuntime previous = runtimes.put(pos, runtime);
        if (previous != null) {
            EventBus.get().unsubscribe(previous);
            previous.close();
        }
        EventBus.get().subscribe(runtime);
        return runtime;
    }

    /** Removes the runtime only when it still belongs to this block entity instance. */
    public static void unregister(InstructionLogisticsControllerBlockEntity blockEntity) {
        Level level = blockEntity.getLevel();
        if (level == null) {
            // setRemoved() can run after the level reference is gone; fall back to identity search.
            removeByInstance(blockEntity);
            return;
        }

        Map<BlockPos, ProgramRuntime> runtimes = BY_DIMENSION.get(level.dimension());
        if (runtimes == null) {
            return;
        }

        BlockPos pos = blockEntity.getBlockPos();
        ProgramRuntime current = runtimes.get(pos);
        if (current == null || current.blockEntity() != blockEntity) {
            return;
        }

        runtimes.remove(pos);
        EventBus.get().unsubscribe(current);
        current.close();
        if (runtimes.isEmpty()) {
            BY_DIMENSION.remove(level.dimension());
        }
    }

    private static void removeByInstance(InstructionLogisticsControllerBlockEntity blockEntity) {
        Iterator<Map.Entry<ResourceKey<Level>, Map<BlockPos, ProgramRuntime>>> dimensions =
                BY_DIMENSION.entrySet().iterator();

        while (dimensions.hasNext()) {
            Map<BlockPos, ProgramRuntime> runtimes = dimensions.next().getValue();
            runtimes.values().removeIf(runtime -> {
                if (runtime.blockEntity() != blockEntity) {
                    return false;
                }
                EventBus.get().unsubscribe(runtime);
                runtime.close();
                return true;
            });
            if (runtimes.isEmpty()) {
                dimensions.remove();
            }
        }
    }

    /** Snapshot of the runtimes in one level; safe to iterate while unregistering. */
    public static Collection<ProgramRuntime> all(ServerLevel level) {
        return all(level.dimension());
    }

    static Collection<ProgramRuntime> all(ResourceKey<Level> dimension) {
        Map<BlockPos, ProgramRuntime> runtimes = BY_DIMENSION.get(dimension);
        if (runtimes == null || runtimes.isEmpty()) {
            return List.of();
        }
        return List.copyOf(runtimes.values());
    }

    public static void clearLevel(ResourceKey<Level> dimension) {
        Map<BlockPos, ProgramRuntime> removed = BY_DIMENSION.remove(dimension);
        if (removed == null) {
            return;
        }
        for (ProgramRuntime runtime : removed.values()) {
            EventBus.get().unsubscribe(runtime);
            runtime.close();
        }
    }

    public static void clearAll() {
        for (ResourceKey<Level> dimension : List.copyOf(BY_DIMENSION.keySet())) {
            clearLevel(dimension);
        }
        BY_DIMENSION.clear();
    }

    public static int size() {
        int total = 0;
        for (Map<BlockPos, ProgramRuntime> runtimes : BY_DIMENSION.values()) {
            total += runtimes.size();
        }
        return total;
    }
}
