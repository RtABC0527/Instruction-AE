package com.github.rtabc.instruction_ae;

import com.github.rtabc.instruction_ae.network.ModNetworkHandler;
import com.github.rtabc.instruction_ae.program.langs.JavaScript.JavaScriptLanguage;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.services.resource.energy.EnergyResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.fluid.FluidResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.item.ItemResourceParser;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParserRegistries;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourceTransferRegistries;
import com.github.rtabc.instruction_ae.program.services.transfer.port.EnergyBlockPort;
import com.github.rtabc.instruction_ae.program.services.transfer.port.FluidBlockPort;
import com.github.rtabc.instruction_ae.program.services.transfer.port.ItemBlockPort;
import com.mojang.logging.LogUtils;
import com.github.rtabc.instruction_ae.init.*;
import guideme.Guide;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.eventbus.api.IEventBus;
import net.minecraftforge.fml.common.Mod;
import net.minecraftforge.fml.event.lifecycle.FMLCommonSetupEvent;
import net.minecraftforge.fml.javafmlmod.FMLJavaModLoadingContext;
import org.slf4j.Logger;

// The value here should match an entry in the META-INF/mods.toml file
@Mod(InstructionAE.MODID)
public class InstructionAE
{
    // Define mod id in a common place for everything to reference
    public static final String MODID = "instruction_ae";
    // Directly reference a slf4j logger
    private static final Logger log = LogUtils.getLogger();

    public InstructionAE(FMLJavaModLoadingContext context){
        IEventBus eventBus = context.getModEventBus();
        ModItems.register(eventBus);
        ModCreativeModeTabs.register(eventBus);
        ModBlocks.register(eventBus);
        ModBlockEntities.register(eventBus);
        ModMenus.register(eventBus);
        ModNetworkHandler.register();

        eventBus.addListener(this::commonSetup);
    }

    public void commonSetup(FMLCommonSetupEvent event){
        //register upgrades
        event.enqueueWork(ModUpgrades::register);

        //register program language
        ProgramLangRegistries.register(new JavaScriptLanguage());

        //register resource parser
        ResourceParserRegistries.register(new ItemResourceParser());
        ResourceParserRegistries.register(new FluidResourceParser());
        ResourceParserRegistries.register(new EnergyResourceParser());

        //register resource transfer
        ResourceTransferRegistries.register(ResourceType.ITEM, ItemBlockPort::open);
        ResourceTransferRegistries.register(ResourceType.FLUID, FluidBlockPort::open);
        ResourceTransferRegistries.register(ResourceType.ENERGY, EnergyBlockPort::open);
    }
}
