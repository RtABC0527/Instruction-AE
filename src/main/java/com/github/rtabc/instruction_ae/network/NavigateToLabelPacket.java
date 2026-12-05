package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.client.navigation.ClientNavigationManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.Arrays;
import java.util.List;
import java.util.Set;
import java.util.function.Supplier;
import java.util.stream.Collectors;

public class NavigateToLabelPacket {
    private final String labelName;
    private final Set<BlockPos> pos;

    public NavigateToLabelPacket(String labelName, Set<BlockPos> pos) {
        this.labelName = labelName;
        this.pos = pos;
    }

    public static void encode(NavigateToLabelPacket msg, FriendlyByteBuf buf) {
        buf.writeUtf(msg.labelName);
        buf.writeLongArray(msg.pos.stream().mapToLong(BlockPos::asLong).toArray());
    }

    public static NavigateToLabelPacket decode(FriendlyByteBuf buf) {
        return new NavigateToLabelPacket(buf.readUtf(), Arrays.stream(buf.readLongArray()).mapToObj(BlockPos::of).collect(Collectors.toUnmodifiableSet()));
    }

    public static void handle(NavigateToLabelPacket msg, Supplier<NetworkEvent.Context> ctx) {
        ctx.get().enqueueWork(() -> {
            ClientNavigationManager.start(msg.labelName, msg.pos);
        });
        ctx.get().setPacketHandled(true);
    }
}
