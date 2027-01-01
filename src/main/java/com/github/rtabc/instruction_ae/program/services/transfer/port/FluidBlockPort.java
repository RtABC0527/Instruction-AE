package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.fluid.FluidResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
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
    private final BlockEntity storageIdentity;

    private FluidBlockPort(IFluidHandler insertHandler, IFluidHandler extractHandler, BlockEntity storageIdentity) {
        this.insertHandler = insertHandler;
        this.extractHandler = extractHandler;
        this.storageIdentity = storageIdentity;
    }

    @Nullable
    public static FluidBlockPort open(Level level, BlockPos pos, TransferConfig config) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IFluidHandler insert = be.getCapability(ForgeCapabilities.FLUID_HANDLER, config.getInsertSide())
                .resolve().orElse(null);
        IFluidHandler extract = config.getInsertSide() == config.getExtractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.FLUID_HANDLER, config.getExtractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new FluidBlockPort(insert, extract, be);
    }

    @Override
    public Object storageIdentity() {
        return storageIdentity;
    }

    @Override
    public String describe() {
        return "fluid handler";
    }

    @Override
    public long insert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, insertHandler, false);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, insertHandler, true);
    }

    @Override
    public long rollbackInsert(ResourceStack stack, TransferConfig config) {
        // The resource came out of this handler; returning it through the target-facing side
        // could fail and lose it.
        return rawInsert(stack, extractHandler, false);
    }

    @Override
    public long extract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, extractHandler, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, extractHandler, true);
    }

    private long rawInsert(ResourceStack stack, IFluidHandler handler, boolean simulate) {
        if (handler == null || !(stack.key() instanceof FluidResourceKey key)) {
            return 0L;
        }

        long remaining = stack.amount();
        long inserted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            FluidStack fluid = key.toFluidStack(chunk);
            if (fluid.isEmpty()) {
                break;
            }

            int got = handler.fill(fluid,
                    simulate ? IFluidHandler.FluidAction.SIMULATE : IFluidHandler.FluidAction.EXECUTE);
            if (got <= 0) {
                break;
            }

            inserted += got;
            remaining -= got;
            // A simulation cannot see the state change of the previous call, so a second call
            // would count the same tank space again. One call is a safe lower bound.
            if (simulate || got < chunk) {
                break;
            }
        }

        return inserted;
    }

    private long rawExtract(ResourceStack stack, IFluidHandler handler, boolean simulate) {
        if (handler == null || !(stack.key() instanceof FluidResourceKey key)) {
            return 0L;
        }

        long remaining = stack.amount();
        long extracted = 0;

        while (remaining > 0) {
            int chunk = (int) Math.min(remaining, Integer.MAX_VALUE);
            FluidStack request = key.toFluidStack(chunk);
            if (request.isEmpty()) {
                break;
            }

            FluidStack drained = handler.drain(request,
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
            // Same cumulative-simulation problem as insert: stop after the simulated call.
            if (simulate || got < chunk) {
                break;
            }
        }

        return extracted;
    }
}
