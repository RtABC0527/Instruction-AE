package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.item.ItemResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.items.IItemHandler;
import org.jetbrains.annotations.Nullable;

import java.util.ArrayList;
import java.util.List;

/**
 * Item handler endpoint for a block. Both handlers are resolved once in {@link #open} and reused
 * for the whole transfer.
 */
public final class ItemBlockPort implements ResourcePort {

    private final IItemHandler insertHandler;
    private final IItemHandler extractHandler;

    private ItemBlockPort(IItemHandler insertHandler, IItemHandler extractHandler) {
        this.insertHandler = insertHandler;
        this.extractHandler = extractHandler;
    }

    @Nullable
    public static ItemBlockPort open(Level level, BlockPos pos, TransferOptions options) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IItemHandler insert = be.getCapability(ForgeCapabilities.ITEM_HANDLER, options.insertSide())
                .resolve().orElse(null);
        IItemHandler extract = options.insertSide() == options.extractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.ITEM_HANDLER, options.extractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new ItemBlockPort(insert, extract);
    }

    @Override
    public String describe() {
        return "item handler";
    }

    @Override
    public long insert(ResourceStack stack, TransferOptions options) {
        return rawInsert(stack, options, false);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferOptions options) {
        return rawInsert(stack, options, true);
    }

    @Override
    public long extract(ResourceStack stack, TransferOptions options) {
        return rawExtract(stack, options, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferOptions options) {
        return rawExtract(stack, options, true);
    }

    private long rawInsert(ResourceStack stack, TransferOptions options, boolean simulate) {
        if (insertHandler == null || !(stack.getKey() instanceof ItemResourceKey key)) {
            return 0L;
        }

        int maxPerStack = key.getMaxStackSize();
        long remaining = stack.getAmount();
        long inserted = 0;

        while (remaining > 0) {
            int batch = (int) Math.min(remaining, maxPerStack);
            ItemStack toInsert = key.toStack(batch);
            if (toInsert.isEmpty()) {
                break;
            }

            int before = toInsert.getCount();
            for (int slot : slots(options.insertSlots(), insertHandler.getSlots())) {
                if (toInsert.isEmpty()) {
                    break;
                }
                toInsert = insertHandler.insertItem(slot, toInsert, simulate);
            }

            int done = before - toInsert.getCount();
            inserted += done;
            remaining -= done;

            // Every slot was tried and the batch still did not fit, so later batches cannot fit either.
            if (done < before) {
                break;
            }
        }

        return inserted;
    }

    private long rawExtract(ResourceStack stack, TransferOptions options, boolean simulate) {
        if (extractHandler == null || !(stack.getKey() instanceof ItemResourceKey key)) {
            return 0L;
        }

        ItemStack filter = key.toStack(1);
        long limit = stack.getAmount();
        long found = 0;

        for (int slot : slots(options.extractSlots(), extractHandler.getSlots())) {
            if (found >= limit) {
                break;
            }

            int want = (int) Math.min(limit - found, Integer.MAX_VALUE);
            ItemStack preview = extractHandler.extractItem(slot, want, true);
            if (preview.isEmpty() || !ItemStack.isSameItemSameTags(filter, preview)) {
                continue;
            }

            if (simulate) {
                found += preview.getCount();
            } else {
                ItemStack got = extractHandler.extractItem(slot, preview.getCount(), false);
                if (!got.isEmpty()) {
                    found += got.getCount();
                }
            }
        }

        return found;
    }

    private static List<Integer> slots(List<Integer> configured, int size) {
        if (configured == null) {
            List<Integer> all = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                all.add(i);
            }
            return all;
        }

        List<Integer> valid = new ArrayList<>(configured.size());
        for (Integer slot : configured) {
            if (slot != null && slot >= 0 && slot < size) {
                valid.add(slot);
            }
        }
        return valid;
    }
}
