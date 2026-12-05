package com.github.rtabc.instruction_ae.init;

import com.github.rtabc.instruction_ae.block.InstructionLogisticsControllerBlock;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import java.util.function.Supplier;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

public class ModBlocks {
    public static final DeferredRegister<Block> BLOCK =
            DeferredRegister.create(ForgeRegistries.BLOCKS, MODID);

    private static <T extends Block> void registerBlockItem(String name,RegistryObject<T> block){
        ModItems.ITEM.register(
                name,
                () -> new BlockItem(block.get(),new Item.Properties())
        );
    }

    public static <T extends Block> RegistryObject<T> registerBlock(String name, Supplier<T> block){
        RegistryObject<T> registryBlock = BLOCK.register(name,block);
        registerBlockItem(name,registryBlock);
        return registryBlock;
    }

    public static final RegistryObject<Block> INSTRUCTION_LOGISTICS_CONTROLLER = registerBlock(
            "instruction_logistics_controller",
            () -> new InstructionLogisticsControllerBlock(
                    BlockBehaviour.Properties.of()
                            .strength(4.0F,60.0F)
            )
    );

    public static void register(IEventBus bus){
        BLOCK.register(bus);
    }
}
