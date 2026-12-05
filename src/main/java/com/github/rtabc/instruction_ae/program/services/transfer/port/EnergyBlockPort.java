package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.energy.EnergyResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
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

    private EnergyBlockPort(IEnergyStorage insertStorage, IEnergyStorage extractStorage) {
        this.insertStorage = insertStorage;
        this.extractStorage = extractStorage;
    }

    @Nullable
    public static EnergyBlockPort open(Level level, BlockPos pos, TransferOptions options) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IEnergyStorage insert = be.getCapability(ForgeCapabilities.ENERGY, options.insertSide())
                .resolve().orElse(null);
        IEnergyStorage extract = options.insertSide() == options.extractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.ENERGY, options.extractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new EnergyBlockPort(insert, extract);
    }

    @Override
    public String describe() {
        return "energy storage";
    }

    @Override
    public long insert(ResourceStack stack, TransferOptions options) {
        return rawInsert(stack, false);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferOptions options) {
        return rawInsert(stack, true);
    }

    @Override
    public long extract(ResourceStack stack, TransferOptions options) {
        return rawExtract(stack, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferOptions options) {
        return rawExtract(stack, true);
    }

    private long rawInsert(ResourceStack stack, boolean simulate) {
        if (insertStorage == null || !(stack.getKey() instanceof EnergyResourceKey)) {
            return 0L;
        }
        if (!insertStorage.canReceive()) {
            return 0L;
        }

        long remaining = stack.getAmount();
        long inserted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            int got = insertStorage.receiveEnergy(chunk, simulate);
            if (got <= 0) {
                break;
            }

            inserted += got;
            remaining -= got;
            if (got < chunk) {
                break;
            }
        }

        return inserted;
    }

    private long rawExtract(ResourceStack stack, boolean simulate) {
        if (extractStorage == null || !(stack.getKey() instanceof EnergyResourceKey)) {
            return 0L;
        }
        if (!extractStorage.canExtract()) {
            return 0L;
        }

        long remaining = stack.getAmount();
        long extracted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            int got = extractStorage.extractEnergy(chunk, simulate);
            if (got <= 0) {
                break;
            }

            extracted += got;
            remaining -= got;
            if (got < chunk) {
                break;
            }
        }

        return extracted;
    }
}
