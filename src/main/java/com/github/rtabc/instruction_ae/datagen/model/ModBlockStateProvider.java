package com.github.rtabc.instruction_ae.datagen.model;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.init.ModBlocks;
import net.minecraft.data.PackOutput;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.client.model.generators.BlockStateProvider;
import net.minecraftforge.client.model.generators.ModelFile;
import net.minecraftforge.common.data.ExistingFileHelper;

public class ModBlockStateProvider extends BlockStateProvider {
    public ModBlockStateProvider(PackOutput output, ExistingFileHelper exFileHelper) {
        super(output, InstructionAE.MODID, exFileHelper);
    }

    @Override
    protected void registerStatesAndModels() {
        simpleBlockWithItem(ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get(),
                new ModelFile.UncheckedModelFile(
                        ResourceLocation.fromNamespaceAndPath(
                                InstructionAE.MODID,
                                "block/instruction_logistics_controller"
                        )
                )
        );
    }
}
