package com.github.rtabc.instruction_ae.item;

import com.github.rtabc.instruction_ae.blockentity.ProgramHost;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.screen.MemoryCardScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/**
 * <pre>
 * MemoryCard:
 *   Tag:
 *     TAG_KEY_LABEL_NOW:String  //store now label name
 *     TAG_KEY_LABELS:CompoundTag  //store total labels
 *       labelName1:long[]
 *         [long, long]  //store BlockPos#asLong
 *       labelName2:long[]
 *         [long, long]
 *       ...
 * </pre>
 * */
public class MemoryCard extends Item {

    private static final Logger log = LoggerFactory.getLogger(MemoryCard.class);

    public static final String TAG_KEY_LABEL_NOW = "labelNow";
    public static final String TAG_KEY_LABELS = "labels";

    public static final int MAX_LABEL_NAME_LENGTH = 32;
    public static final int MAX_LABEL_COUNT = 64;
    public static final int MAX_POSITIONS_PER_LABEL = 4096;
    public static final int MAX_TOTAL_POSITIONS = 16384;

    public MemoryCard() {
        super(new Item.Properties().stacksTo(1));
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(Level pLevel, @NotNull Player pPlayer, @NotNull InteractionHand pUsedHand) {
        if(!pLevel.isClientSide) return InteractionResultHolder.pass(pPlayer.getItemInHand(pUsedHand));
        Minecraft.getInstance().setScreen(
                new MemoryCardScreen(pUsedHand)
        );
        return InteractionResultHolder.success(pPlayer.getItemInHand(pUsedHand));
    }

    @Override
    public InteractionResult onItemUseFirst(ItemStack stack, UseOnContext context) {
        Level level = context.getLevel();
        Player player = context.getPlayer();
        if (player == null) return InteractionResult.SUCCESS;
        BlockPos pos = context.getClickedPos().immutable();
        CompoundTag tag = stack.getOrCreateTag();
        CompoundTag labels = tag.getCompound(TAG_KEY_LABELS);
        String labelNow = tag.getString(TAG_KEY_LABEL_NOW);

        if (!level.isClientSide) {
            if(level.getBlockEntity(pos) instanceof ProgramHost be){
                applyLabels(be, labels, player);
            }else{
                addBlockToLabel(stack, labels, labelNow, pos, player, tag);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /** Whether the card already contains a label. */
    public static boolean hasLabel(ItemStack stack, String label) {
        if (!isMemoryCard(stack) || label == null || label.isBlank()) {
            return false;
        }
        CompoundTag tag = stack.getTag();
        return tag != null && tag.getCompound(TAG_KEY_LABELS).contains(label);
    }

    /** Adds a label as an empty position list; returns true when the card changed. */
    public static boolean addLabel(ItemStack stack, String label) {
        if (!isMemoryCard(stack) || label == null || label.isBlank()
                || label.length() > MAX_LABEL_NAME_LENGTH) {
            return false;
        }
        CompoundTag labels = stack.getOrCreateTagElement(TAG_KEY_LABELS);
        if (labels.contains(label)) {
            return false;
        }
        if (labels.size() >= MAX_LABEL_COUNT) {
            return false;
        }
        labels.putLongArray(label, new long[0]);
        return true;
    }

    /** Selects an existing label; returns true when the selected label changed. */
    public static boolean selectLabel(ItemStack stack, String label) {
        if (!isMemoryCard(stack) || label == null || label.isBlank() || !hasLabel(stack, label)) {
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag();
        if (label.equals(tag.getString(TAG_KEY_LABEL_NOW))) {
            return false;
        }
        tag.putString(TAG_KEY_LABEL_NOW, label);
        return true;
    }

    /** Removes a label and clears the selection only when it pointed at that label. */
    public static boolean clearLabel(ItemStack stack, String label) {
        if (!isMemoryCard(stack) || label == null || label.isBlank()) {
            return false;
        }
        CompoundTag tag = stack.getOrCreateTag();
        CompoundTag labels = tag.getCompound(TAG_KEY_LABELS);
        boolean changed = false;
        if (labels.contains(label)) {
            labels.remove(label);
            changed = true;
        }
        if (label.equals(tag.getString(TAG_KEY_LABEL_NOW))) {
            tag.putString(TAG_KEY_LABEL_NOW, "");
            changed = true;
        }
        return changed;
    }

    private static boolean isMemoryCard(ItemStack stack) {
        return stack != null && !stack.isEmpty() && stack.is(ModItems.MEMORY_CARD.get());
    }

    /**
     * Hands the card's labels to the controller and tells the player what actually happened.
     * Previously this was silent, which made a failed submit indistinguishable from an empty label.
     */
    private static void applyLabels(ProgramHost be,
                                    CompoundTag labels,
                                    Player player) {
        int labelCount = 0;
        int blockCount = 0;
        int emptyLabels = 0;

        for (String key : labels.getAllKeys()) {
            int size = labels.getLongArray(key).length;
            if (size > 0) {
                labelCount++;
                blockCount += size;
            } else {
                emptyLabels++;
            }
        }

        if (!be.setLabels(labels)) {
            player.displayClientMessage(
                    Component.translatable("warn.instruction_ae.no_usable_labels"), false);
            return;
        }

        player.displayClientMessage(
                Component.translatable("info.instruction_ae.labels_applied", labelCount, blockCount), true);

        if (emptyLabels > 0) {
            player.displayClientMessage(
                    Component.translatable("warn.instruction_ae.empty_labels_ignored", emptyLabels), false);
        }
    }

    private static void addBlockToLabel(ItemStack stack, CompoundTag labels, String labelNow, BlockPos pos, Player player, CompoundTag tag) {
        if (labelNow == null || labelNow.isEmpty()) {
            player.displayClientMessage(Component.translatable("warn.instruction_ae.no_label_selected"), true);
            return;
        }

        List<BlockPos> positions = new ArrayList<>(Arrays.stream(labels.getLongArray(labelNow))
                .boxed()
                .map(l -> BlockPos.of(l).immutable())
                .toList());

        if (!positions.contains(pos)) {
            boolean labelMissing = !labels.contains(labelNow);
            if (labelNow.length() > MAX_LABEL_NAME_LENGTH
                    || (labelMissing && labels.size() >= MAX_LABEL_COUNT)
                    || positions.size() >= MAX_POSITIONS_PER_LABEL
                    || totalPositions(labels) >= MAX_TOTAL_POSITIONS) {
                player.displayClientMessage(Component.translatable("warn.instruction_ae.label_limit_reached"), true);
                return;
            }
            positions.add(pos);
            player.displayClientMessage(Component.translatable("info.instruction_ae.block_added", pos.toShortString(), labelNow), true);
        } else {
            //if found,remove pos
            positions.remove(pos);
            player.displayClientMessage(Component.translatable("info.instruction_ae.block_removed", pos.toShortString(), labelNow), true);
        }

        //update
        labels.putLongArray(labelNow,
                positions.stream()
                        .map(BlockPos::asLong)
                        .toList()
        );
        tag.put(TAG_KEY_LABELS, labels);
        stack.setTag(tag);
        player.getInventory().setChanged();
    }

    private static int totalPositions(CompoundTag labels) {
        int total = 0;
        for (String key : labels.getAllKeys()) {
            total += labels.getLongArray(key).length;
        }
        return total;
    }
}
