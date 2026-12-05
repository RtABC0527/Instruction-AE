package com.github.rtabc.instruction_ae.init;

import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

public class ModBlockEntities {
    public static final DeferredRegister<BlockEntityType<?>> BLOCK_ENTITY =
            DeferredRegister.create(ForgeRegistries.BLOCK_ENTITY_TYPES, MODID);

    public static final RegistryObject<BlockEntityType<InstructionLogisticsControllerBlockEntity>>
            INSTRUCTION_LOGISTICS_CONTROLLER_BLOCK_ENTITY = BLOCK_ENTITY.register(
                    "instruction_logistics_controller_block_entity",
            () -> BlockEntityType.Builder.of(
                    InstructionLogisticsControllerBlockEntity::new,
                    ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get()
            ).build(null)
    );

    public static void register(IEventBus bus){
        BLOCK_ENTITY.register(bus);
    }
}
