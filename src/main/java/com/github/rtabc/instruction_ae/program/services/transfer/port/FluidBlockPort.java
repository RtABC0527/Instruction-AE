package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.fluid.FluidResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.fluids.FluidStack;
import net.minecraftforge.fluids.capability.IFluidHandler;
import org.jetbrains.annotations.Nullable;

/**
 * Fluid endpoint for a block.
 *
 * <p>Forge fill/drain cannot target a slot, so {@code insertSlots} and {@code extractSlots} are
 * ignored.</p>
 */
public final class FluidBlockPort implements ResourcePort {

    private final IFluidHandler insertHandler;
    private final IFluidHandler extractHandler;

    private FluidBlockPort(IFluidHandler insertHandler, IFluidHandler extractHandler) {
        this.insertHandler = insertHandler;
        this.extractHandler = extractHandler;
    }

    @Nullable
    public static FluidBlockPort open(Level level, BlockPos pos, TransferOptions options) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IFluidHandler insert = be.getCapability(ForgeCapabilities.FLUID_HANDLER, options.insertSide())
                .resolve().orElse(null);
        IFluidHandler extract = options.insertSide() == options.extractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.FLUID_HANDLER, options.extractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new FluidBlockPort(insert, extract);
    }

    @Override
    public String describe() {
        return "fluid handler";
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
        if (insertHandler == null || !(stack.getKey() instanceof FluidResourceKey key)) {
            return 0L;
        }

        long remaining = stack.getAmount();
        long inserted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            FluidStack fluid = key.toFluidStack(chunk);
            if (fluid.isEmpty()) {
                break;
            }

            int got = insertHandler.fill(fluid,
                    simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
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
        if (extractHandler == null || !(stack.getKey() instanceof FluidResourceKey key)) {
            return 0L;
        }

        long remaining = stack.getAmount();
        long extracted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            FluidStack request = key.toFluidStack(chunk);
            if (request.isEmpty()) {
                break;
            }

            FluidStack drained = extractHandler.drain(request,
                    simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
            if (drained == null || drained.isEmpty()) {
                break;
            }

            int got = drained.getAmount();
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
