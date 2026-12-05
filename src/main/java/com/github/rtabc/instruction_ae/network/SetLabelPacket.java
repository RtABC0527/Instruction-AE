package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.init.ModItems;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

import static com.github.rtabc.instruction_ae.item.InstructionMemoryCard.TAG_KEY_LABEL_NOW;

public class SetLabelPacket {
    private String labelName;

    public SetLabelPacket(String labelName) {
        this.labelName = labelName;
    }

    public static void encode(SetLabelPacket packet, FriendlyByteBuf buf) {
        buf.writeUtf(packet.labelName);
    }

    public static SetLabelPacket decode(FriendlyByteBuf buf) {
        return new SetLabelPacket(buf.readUtf());
    }

    public static void handle(SetLabelPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if(player == null) return;
            ItemStack stack = player.getMainHandItem();
            if(stack.isEmpty() || !stack.is(ModItems.INSTRUCTION_MEMORY_CARD.get())) return;

            stack.getOrCreateTag().putString(TAG_KEY_LABEL_NOW,packet.labelName);

            //update
            player.getInventory().setChanged();
        });
        context.setPacketHandled(true);
    }
}
