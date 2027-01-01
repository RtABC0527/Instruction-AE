package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.item.MemoryCard;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

/**
 * One server-bound memory-card label edit.
 *
 * <p>The client's local card tag is updated for immediate UI feedback; the server repeats the
 * same operation through {@link MemoryCard} and remains the authority.</p>
 */
public class MemoryCardLabelPacket {

    public enum Action {
        /** Add the label when missing, then select it. */
        CREATE,
        /** Select an existing label. */
        SELECT,
        /** Remove the label, clearing the selection only when it pointed at it. */
        CLEAR
    }

    private final Action action;
    private final InteractionHand hand;
    private final String labelName;

    public MemoryCardLabelPacket(Action action, InteractionHand hand, String labelName) {
        this.action = action;
        this.hand = hand;
        this.labelName = labelName;
    }

    public static void encode(MemoryCardLabelPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.action);
        buf.writeEnum(packet.hand);
        buf.writeUtf(packet.labelName);
    }

    public static MemoryCardLabelPacket decode(FriendlyByteBuf buf) {
        return new MemoryCardLabelPacket(
                buf.readEnum(Action.class),
                buf.readEnum(InteractionHand.class),
                buf.readUtf());
    }

    public static void handle(MemoryCardLabelPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if (player == null) return;
            if (packet.hand == null) return;

            ItemStack stack = player.getItemInHand(packet.hand);
            if (stack.isEmpty() || !stack.is(ModItems.MEMORY_CARD.get())) return;
            if (packet.labelName == null || packet.labelName.isBlank()) return;

            boolean changed = switch (packet.action) {
                case CREATE -> MemoryCard.addLabel(stack, packet.labelName)
                        | MemoryCard.selectLabel(stack, packet.labelName);
                case SELECT -> MemoryCard.selectLabel(stack, packet.labelName);
                case CLEAR -> MemoryCard.clearLabel(stack, packet.labelName);
            };
            if (changed) {
                player.getInventory().setChanged();
            }
        });
        context.setPacketHandled(true);
    }
}
