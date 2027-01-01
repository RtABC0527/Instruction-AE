package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.energy.EnergyResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.Nullable;

/**
 * FE endpoint for a block.
 *
 * <p>Forge receiveEnergy/extractEnergy cannot target a slot, so the slot lists are ignored.</p>
 */
public final class EnergyBlockPort implements ResourcePort {

    private final IEnergyStorage insertStorage;
    private final IEnergyStorage extractStorage;
    private final BlockEntity storageIdentity;

    private EnergyBlockPort(IEnergyStorage insertStorage, IEnergyStorage extractStorage, BlockEntity storageIdentity) {
        this.insertStorage = insertStorage;
        this.extractStorage = extractStorage;
        this.storageIdentity = storageIdentity;
    }

    @Nullable
    public static EnergyBlockPort open(Level level, BlockPos pos, TransferConfig config) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IEnergyStorage insert = be.getCapability(ForgeCapabilities.ENERGY, config.getInsertSide())
                .resolve().orElse(null);
        IEnergyStorage extract = config.getInsertSide() == config.getExtractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.ENERGY, config.getExtractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new EnergyBlockPort(insert, extract, be);
    }

    @Override
    public Object storageIdentity() {
        return storageIdentity;
    }

    @Override
    public String describe() {
        return "energy storage";
    }

    @Override
    public long insert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, insertStorage, false);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, insertStorage, true);
    }

    @Override
    public long rollbackInsert(ResourceStack stack, TransferConfig config) {
        // Return to the storage the energy was extracted from, not the target-facing one.
        return rawInsert(stack, extractStorage, false);
    }

    @Override
    public long extract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, extractStorage, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, extractStorage, true);
    }

    private long rawInsert(ResourceStack stack, IEnergyStorage storage, boolean simulate) {
        if (storage == null || !(stack.key() instanceof EnergyResourceKey)) {
            return 0L;
        }
        if (!storage.canReceive()) {
            return 0L;
        }

        long remaining = stack.amount();
        long inserted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            int got = storage.receiveEnergy(chunk, simulate);
            if (got <= 0) {
                break;
            }

            inserted += got;
            remaining -= got;
            // One simulated call is a safe lower bound; more would recount the same capacity.
            if (simulate || got < chunk) {
                break;
            }
        }

        return inserted;
    }

    private long rawExtract(ResourceStack stack, IEnergyStorage storage, boolean simulate) {
        if (storage == null || !(stack.key() instanceof EnergyResourceKey)) {
            return 0L;
        }
        if (!storage.canExtract()) {
            return 0L;
        }

        long remaining = stack.amount();
        long extracted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            int got = storage.extractEnergy(chunk, simulate);
            if (got <= 0) {
                break;
            }

            extracted += got;
            remaining -= got;
            // Same cumulative-simulation problem as insert: stop after the simulated call.
            if (simulate || got < chunk) {
                break;
            }
        }

        return extracted;
    }
}
