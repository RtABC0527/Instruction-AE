package com.github.rtabc.instruction_ae.program.services.storage;

import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import com.github.rtabc.instruction_ae.program.services.transfer.PortCache;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
import net.minecraft.world.level.Level;

import java.util.Optional;

/**
 * A storage handle a script can hold: it only says where something is and never owns a handler.
 *
 * <p>The actual IO is done by {@link ResourcePort}, created by {@link #openPort} when a
 * transfer starts and reused for the rest of the script run through {@link PortCache}.</p>
 */
public interface StoragePort {

    String describe();

    /**
     * Resolves this handle into an endpoint for the given resource type.
     *
     * @return {@link Optional#empty()} when the endpoint does not support this resource
     */
    Optional<ResourcePort> openPort(Level level, ResourceType type, TransferOptions options, PortCache cache);
}
