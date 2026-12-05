package com.github.rtabc.instruction_ae.program.services.transfer;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;

/**
 * Endpoint cache for a single script run.
 *
 * <p>The key is position + resource type + both sides. Slots only affect which slots are
 * iterated, never the handler itself.</p>
 */
public final class PortCache {

    private final Map<Key, Optional<ResourcePort>> cache = new HashMap<>();

    @Nullable
    public ResourcePort get(Level level, BlockPos pos, ResourceType type, TransferOptions options) {
        Key key = new Key(pos.asLong(), type, options.insertSide(), options.extractSide());
        return cache.computeIfAbsent(key, ignored -> Optional.ofNullable(open(level, pos, type, options)))
                .orElse(null);
    }

    private static ResourcePort open(Level level, BlockPos pos, ResourceType type, TransferOptions options) {
        ResourceTransfer factory = ResourceTransferRegistries.get(type);
        if (factory == null) {
            return null;
        }
        try {
            return factory.open(level, pos, options);
        } catch (RuntimeException e) {
            return null;
        }
    }

    private record Key(long pos, ResourceType type, Direction insertSide, Direction extractSide) {
    }
}
