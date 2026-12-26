package com.github.rtabc.instruction_ae.network;

import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.network.NetworkRegistry;
import net.minecraftforge.network.simple.SimpleChannel;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

public class ModNetworkHandler {
    public static final String PROTOCOL_VERSION = "2";
    public static final SimpleChannel INSTRUCTION_AE_NET_CHANNEL = NetworkRegistry.newSimpleChannel(
            ResourceLocation.fromNamespaceAndPath(MODID, "main"),
            () -> PROTOCOL_VERSION,
            PROTOCOL_VERSION::equals,
            PROTOCOL_VERSION::equals
    );
    private static int packetId = 0;
    public static void register(){
        INSTRUCTION_AE_NET_CHANNEL.registerMessage(
                packetId++,
                ProgramTextPacket.class,
                ProgramTextPacket::encode,
                ProgramTextPacket::decode,
                ProgramTextPacket::handle
        );

        INSTRUCTION_AE_NET_CHANNEL.registerMessage(
                packetId++,
                MemoryCardLabelPacket.class,
                MemoryCardLabelPacket::encode,
                MemoryCardLabelPacket::decode,
                MemoryCardLabelPacket::handle
        );

        INSTRUCTION_AE_NET_CHANNEL.registerMessage(
                packetId++,
                HighlightBlockPacket.class,
                HighlightBlockPacket::encode,
                HighlightBlockPacket::decode,
                HighlightBlockPacket::handle
        );
    }
}
