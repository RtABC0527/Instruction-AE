package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.client.highlight.ClientHighlightManager;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

public class HighlightBlockPacket {
    public enum Action {
            ADD, REMOVE, CLEAR
    };

    private final String label;
    private final BlockPos pos;
    private final Action action;

    public HighlightBlockPacket(String label, BlockPos pos, Action action) {
        this.label = label;
        this.pos = pos;
        this.action = action;
    }

    public static void encode(HighlightBlockPacket packet, FriendlyByteBuf buf) {
        buf.writeEnum(packet.action);
        buf.writeUtf(packet.label);
        if (packet.action != Action.CLEAR) buf.writeBlockPos(packet.pos);
    }

    public static HighlightBlockPacket decode(FriendlyByteBuf buf) {
        Action action = buf.readEnum(Action.class);
        String label = buf.readUtf();
        BlockPos pos = action != Action.CLEAR ? buf.readBlockPos() : null;
        return new HighlightBlockPacket(label, pos, action);
    }

    public static void handle(HighlightBlockPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            switch (packet.action) {
                case ADD -> ClientHighlightManager.add(packet.label, packet.pos);
                case REMOVE -> ClientHighlightManager.remove(packet.label, packet.pos);
                case CLEAR -> ClientHighlightManager.clear();
            }
        });
        context.setPacketHandled(true);
    }
}
