package com.github.rtabc.instruction_ae.datagen;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.datagen.model.ModBlockStateProvider;
import com.github.rtabc.instruction_ae.datagen.model.ModItemModelProvider;
import com.github.rtabc.instruction_ae.datagen.loot.ModLootTableProvider;
import com.github.rtabc.instruction_ae.datagen.recipe.ModRecipeProvider;
import com.github.rtabc.instruction_ae.datagen.tag.ModBlockTagProvider;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.DataGenerator;
import net.minecraft.data.PackOutput;
import net.minecraftforge.common.data.ExistingFileHelper;
import net.minecraftforge.data.event.GatherDataEvent;
import net.minecraftforge.eventbus.api.SubscribeEvent;
import net.minecraftforge.fml.common.Mod;

import java.util.concurrent.CompletableFuture;

@Mod.EventBusSubscriber(modid = InstructionAE.MODID, bus = Mod.EventBusSubscriber.Bus.MOD)
public class ModDataGenerator {
    @SubscribeEvent
    public static void gatherData(GatherDataEvent event) {
        DataGenerator generator = event.getGenerator();
        PackOutput packOutput = event.getGenerator().getPackOutput();
        ExistingFileHelper fileHelper = event.getExistingFileHelper();
        CompletableFuture<HolderLookup.Provider> lookupProvider = event.getLookupProvider();

        // ==== server ====
        generator.addProvider(event.includeServer(), ModLootTableProvider.create(packOutput));
        generator.addProvider(event.includeServer(), new ModBlockTagProvider(packOutput, lookupProvider, fileHelper));
        generator.addProvider(event.includeServer(), new ModRecipeProvider(packOutput));

        // ==== client ====
        generator.addProvider(event.includeClient(), new ModBlockStateProvider(packOutput, fileHelper));
        generator.addProvider(event.includeClient(), new ModItemModelProvider(packOutput, fileHelper));
    }
}
