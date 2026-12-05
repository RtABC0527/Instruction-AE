package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.init.ModItems;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

import static com.github.rtabc.instruction_ae.item.InstructionMemoryCard.TAG_KEY_LABELS;

public class AddLabelPacket {
    private String labelName;

    public AddLabelPacket(String labelName) {
        this.labelName = labelName;
    }

    public static void encode(AddLabelPacket packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.labelName);
    }

    public static AddLabelPacket decode(FriendlyByteBuf buf) {
        return new AddLabelPacket(buf.readUtf());
    }

    public static void handle(AddLabelPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if(player == null) return;
            ItemStack stack = player.getMainHandItem();
            if(stack.isEmpty() || !stack.is(ModItems.INSTRUCTION_MEMORY_CARD.get())) return;

            CompoundTag labelTags = stack.getOrCreateTagElement(TAG_KEY_LABELS);
            if (!labelTags.contains(packet.labelName)) {
                labelTags.putLongArray(packet.labelName,new long[0]);
                //update
                player.getInventory().setChanged();
            }
        });
        context.setPacketHandled(true);
    }
}
