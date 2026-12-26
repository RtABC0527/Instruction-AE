package com.github.rtabc.instruction_ae.program.services.transfer.port;

import com.github.rtabc.instruction_ae.program.services.resource.item.ItemResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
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
    private final BlockEntity storageIdentity;

    private ItemBlockPort(IItemHandler insertHandler, IItemHandler extractHandler, BlockEntity storageIdentity) {
        this.insertHandler = insertHandler;
        this.extractHandler = extractHandler;
        this.storageIdentity = storageIdentity;
    }

    @Nullable
    public static ItemBlockPort open(Level level, BlockPos pos, TransferConfig config) {
        if (!level.isLoaded(pos)) {
            return null;
        }
        BlockEntity be = level.getBlockEntity(pos);
        if (be == null) {
            return null;
        }

        IItemHandler insert = be.getCapability(ForgeCapabilities.ITEM_HANDLER, config.getInsertSide())
                .resolve().orElse(null);
        IItemHandler extract = config.getInsertSide() == config.getExtractSide()
                ? insert
                : be.getCapability(ForgeCapabilities.ITEM_HANDLER, config.getExtractSide()).resolve().orElse(null);

        if (insert == null && extract == null) {
            return null;
        }
        return new ItemBlockPort(insert, extract, be);
    }

    @Override
    public Object storageIdentity() {
        return storageIdentity;
    }

    @Override
    public String describe() {
        return "item handler";
    }

    @Override
    public long insert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, config, false);
    }

    @Override
    public long simulateInsert(ResourceStack stack, TransferConfig config) {
        return rawInsert(stack, config, true);
    }

    @Override
    public long extract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, config, false);
    }

    @Override
    public long simulateExtract(ResourceStack stack, TransferConfig config) {
        return rawExtract(stack, config, true);
    }

    private long rawInsert(ResourceStack stack, TransferConfig config, boolean simulate) {
        if (insertHandler == null || !(stack.key() instanceof ItemResourceKey key)) {
            return 0L;
        }

        int maxPerStack = key.getMaxStackSize();
        long remaining = stack.amount();
        long inserted = 0;

        while (remaining > 0) {
            int batch = (int) Math.min(remaining, maxPerStack);
            ItemStack toInsert = key.toStack(batch);
            if (toInsert.isEmpty()) {
                break;
            }

            int before = toInsert.getCount();
            for (int slot : slots(config.getInsertSlots(), insertHandler.getSlots())) {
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

    private long rawExtract(ResourceStack stack, TransferConfig config, boolean simulate) {
        if (extractHandler == null || !(stack.key() instanceof ItemResourceKey key)) {
            return 0L;
        }

        ItemStack filter = key.toStack(1);
        long limit = stack.amount();
        long found = 0;

        for (int slot : slots(config.getExtractSlots(), extractHandler.getSlots())) {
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

    private static List<Integer> slots(int[] configured, int size) {
        if (configured == null) {
            List<Integer> all = new ArrayList<>(size);
            for (int i = 0; i < size; i++) {
                all.add(i);
            }
            return all;
        }

        List<Integer> valid = new ArrayList<>(configured.length);
        for (int slot : configured) {
            if (slot >= 0 && slot < size) {
                valid.add(slot);
            }
        }
        return valid;
    }
}
