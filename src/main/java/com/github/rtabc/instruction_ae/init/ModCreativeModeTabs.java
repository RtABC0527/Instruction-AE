package com.github.rtabc.instruction_ae.init;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import net.minecraft.world.item.ItemStack;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.RegistryObject;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

public class ModCreativeModeTabs {
    public static final DeferredRegister<CreativeModeTab> CREATIVE_MODE_TAB =
            DeferredRegister.create(Registries.CREATIVE_MODE_TAB, MODID);

    public static final RegistryObject<CreativeModeTab> INSTRUCTION_AE_TAB =
            CREATIVE_MODE_TAB.register(
                    "instruction_ae",
                    () -> CreativeModeTab.builder()
                            .icon(() -> new ItemStack(ModItems.INSTRUCTION_MEMORY.get()))
                            .title(Component.translatable("itemGroup.instruction_ae_tab"))
                            .displayItems(((pParameters, pOutput) -> {
                                pOutput.accept(ModItems.INSTRUCTION_MEMORY.get());
                                pOutput.accept(ModItems.INSTRUCTION_MEMORY_CARD.get());
                                pOutput.accept(ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get());
                            }))
                            .build()
            );

    public static void register(IEventBus bus) {
        CREATIVE_MODE_TAB.register(bus);
    }
}
