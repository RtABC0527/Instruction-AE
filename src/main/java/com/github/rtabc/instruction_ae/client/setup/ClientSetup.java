package com.github.rtabc.instruction_ae.client.setup;

import appeng.init.client.InitScreens;
import com.github.rtabc.instruction_ae.menu.InstructionLogisticsControllerMenu;
import com.github.rtabc.instruction_ae.screen.InstructionLogisticsControllerScreen;
import net.minecraftforge.api.distmarker.Dist;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLClientSetupEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.github.rtabc.instruction_ae.InstructionAE.MODID;

@Mod.EventBusSubscriber(modid = MODID ,bus =Mod.EventBusSubscriber.Bus.MOD, value = Dist.CLIENT)
public class ClientSetup {
    private static final Logger log = LoggerFactory.getLogger(ClientSetup.class);

    @SubscribeEvent
    public static void onClientSetup(FMLClientSetupEvent event) {
        InitScreens.register(
                InstructionLogisticsControllerMenu.MENU_TYPE,
                InstructionLogisticsControllerScreen::new,
                "/screens/instruction_logistics_controller.json"
        );
    }
}
