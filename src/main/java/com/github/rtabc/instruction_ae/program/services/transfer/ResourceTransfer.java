package com.github.rtabc.instruction_ae.program.services.transfer;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.Nullable;

/**
 * Endpoint factory: resolves a block position and options into a {@link ResourcePort} that can
 * be read and written repeatedly.
 *
 * <p>Returns {@code null} when the block or its capability is missing; the caller turns that
 * into {@code FailureReason.NO_MOVES}.</p>
 */
@FunctionalInterface
public interface ResourceTransfer {

    @Nullable
    ResourcePort open(Level level, BlockPos pos, TransferOptions options);
}
