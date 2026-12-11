package com.github.rtabc.instruction_ae.init;


import com.github.rtabc.instruction_ae.item.MemoryCard;
import net.minecraft.world.item.Item;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

public class ModItems {
    public static final DeferredRegister<Item> ITEM =
            DeferredRegister.create(ForgeRegistries.ITEMS, MODID);

    public static final RegistryObject<Item> MEMORY =
            ITEM.register(
                    "memory",
                    () -> new Item(new Item.Properties().stacksTo(1))
            );

    public static final RegistryObject<Item> MEMORY_CARD =
            ITEM.register(
                    "memory_card",
                    () -> new MemoryCard(new Item.Properties().stacksTo(1))
            );

    public static void register(IEventBus bus){
        ITEM.register(bus);
    }
}
