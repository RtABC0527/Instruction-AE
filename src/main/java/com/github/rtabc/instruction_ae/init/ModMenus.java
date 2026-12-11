package com.github.rtabc.instruction_ae.init;

import com.github.rtabc.instruction_ae.menu.LogisticsControllerMenu;
import net.minecraft.world.inventory.MenuType;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.registries.DeferredRegister;
import net.minecraftforge.registries.ForgeRegistries;
import net.minecraftforge.registries.RegistryObject;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;


public class ModMenus {
    public static final DeferredRegister<MenuType<?>> MENU =
            DeferredRegister.create(ForgeRegistries.MENU_TYPES, MODID);

    public static final RegistryObject<MenuType<LogisticsControllerMenu>> LOGISTICS_CONTROLLER_MENU =
            MENU.register(
                    "logistics_controller_menu",
                    () -> LogisticsControllerMenu.MENU_TYPE
            );

    public static void register(IEventBus bus){
        MENU.register(bus);
    }
}
