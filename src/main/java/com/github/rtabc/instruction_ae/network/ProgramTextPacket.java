package com.github.rtabc.instruction_ae.network;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
import net.minecraft.core.BlockPos;
import net.minecraft.network.FriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.network.NetworkEvent;

import java.util.function.Supplier;

import static com.github.rtabc.instruction_ae.item.InstructionMemoryCard.setProgramText;

public class ProgramTextPacket {
    private final BlockPos pos;
    private final String programText;
    private final ProgramLanguage lang;
    public static final short MAX_PROGRAM_TEXT_SIZE = Short.MAX_VALUE;

    public ProgramTextPacket(BlockPos pos, String programText, ProgramLanguage lang) {
        this.pos = pos;
        this.programText = programText;
        this.lang = lang;
    }

    public static void encode(ProgramTextPacket packet, FriendlyByteBuf buf) {
        buf.writeBlockPos(packet.pos);
        buf.writeUtf(packet.programText,MAX_PROGRAM_TEXT_SIZE);
        buf.writeUtf(packet.lang.getID());
    }

    public static ProgramTextPacket decode(FriendlyByteBuf buf) {
        return new ProgramTextPacket(
                buf.readBlockPos(),
                buf.readUtf(MAX_PROGRAM_TEXT_SIZE),
                ProgramLangRegistries.byId(buf.readUtf())
        );
    }

    public static void handle(ProgramTextPacket packet, Supplier<NetworkEvent.Context> ctx) {
        NetworkEvent.Context context = ctx.get();
        context.enqueueWork(() -> {
            ServerPlayer player = context.getSender();
            if(player == null) return;
            if(!player.canReach(packet.pos, 0.5)) return;
            Level level = player.level();
            if(!level.isLoaded(packet.pos)) return;
            BlockEntity be = level.getBlockEntity(packet.pos);


            if (be instanceof InstructionLogisticsControllerBlockEntity instructionLogisticsControllerBlockEntity){
                ItemStack stack = instructionLogisticsControllerBlockEntity
                        .getItemHandler()
                        .getStackInSlot(0);
                if (!stack.isEmpty()){
                    setProgramText(stack, packet.programText, packet.lang);
                    instructionLogisticsControllerBlockEntity
                            .getItemHandler()
                            .setStackInSlot(0,stack);

                    //update
                    instructionLogisticsControllerBlockEntity.setChanged();
                    BlockState state = instructionLogisticsControllerBlockEntity.getBlockState();
                    level.sendBlockUpdated(packet.pos, state, state, 3);
                }
            }
        });
        context.setPacketHandled(true);
    }
}
