package com.github.rtabc.instruction_ae.item;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.network.HighlightBlockPacket;
import com.github.rtabc.instruction_ae.network.ModNetworkHandler;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
import com.github.rtabc.instruction_ae.screen.InstructionMemoryCardScreen;
import net.minecraft.client.Minecraft;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraftforge.network.PacketDistributor;
import org.jetbrains.annotations.NotNull;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Set;

import static com.github.rtabc.instruction_ae.init.ModItems.INSTRUCTION_MEMORY;

/**
 * <pre>
 * InstructionMemoryCard:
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
public class InstructionMemoryCard extends Item {

    private static final Logger log = LoggerFactory.getLogger(InstructionMemoryCard.class);

    public static final String TAG_KEY_LABEL_NOW = "labelNow";
    public static final String TAG_KEY_LABELS = "labels";

    public InstructionMemoryCard(Properties pProperties) {
        super(pProperties);
    }

    @Override
    public @NotNull InteractionResultHolder<ItemStack> use(Level pLevel, @NotNull Player pPlayer, @NotNull InteractionHand pUsedHand) {
        if(!pLevel.isClientSide) return InteractionResultHolder.pass(pPlayer.getItemInHand(pUsedHand));
        Minecraft.getInstance().setScreen(
                new InstructionMemoryCardScreen()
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
            if(level.getBlockEntity(pos) instanceof InstructionLogisticsControllerBlockEntity be){
                applyLabels(be, labels, player);
            }else{
                addBlockToLabel(stack, labels, labelNow, pos, player, tag);
            }
        }
        return InteractionResult.SUCCESS;
    }

    /**
     * Hands the card's labels to the controller and tells the player what actually happened.
     * Previously this was silent, which made a failed submit indistinguishable from an empty label.
     */
    private static void applyLabels(InstructionLogisticsControllerBlockEntity be,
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

        if(!positions.contains(pos)) {
            //if not found,add pos
            positions.add(pos);
            ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> (ServerPlayer) player),
                    new HighlightBlockPacket(labelNow, pos, HighlightBlockPacket.Action.ADD)
            );

            player.displayClientMessage(Component.translatable("info.instruction_ae.block_added", pos.toShortString(), labelNow), true);
        }else{
            //if found,remove pos
            positions.remove(pos);
            ModNetworkHandler.INSTRUCTION_AE_NET_CHANNEL.send(
                    PacketDistributor.PLAYER.with(() -> (ServerPlayer) player),
                    new HighlightBlockPacket(labelNow, pos, HighlightBlockPacket.Action.REMOVE)
            );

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

    public static String getProgramLang(ItemStack stack) {
        if(stack == null) return null;
        if(stack.isEmpty()) return null;
        if(!stack.is(INSTRUCTION_MEMORY.get())) return null;
        if(!stack.getOrCreateTag().contains("lang")) return "";
        return stack.getOrCreateTag().getString("lang");
    }

    public static String getProgramText(ItemStack stack) {
        if(stack == null) return null;
        if(stack.isEmpty()) return null;
        if(!stack.is(INSTRUCTION_MEMORY.get())) return null;
        if(!stack.getOrCreateTag().contains("text")) return "";
        return stack.getOrCreateTag().getString("text");
    }

    public static void setProgramText(ItemStack stack, String text, ProgramLanguage lang) {
        if(stack == null) return;
        if(stack.isEmpty()) return;
        if(!stack.is(INSTRUCTION_MEMORY.get())) return;
        if(!stack.getOrCreateTag().contains("text")) stack.getOrCreateTag().putString("text", "");;
        stack.getOrCreateTag().putString("text", text);
        if(!stack.getOrCreateTag().contains("lang")) stack.getOrCreateTag().putString("lang", "");;
        stack.getOrCreateTag().putString("lang", lang.getID());
    }
}
