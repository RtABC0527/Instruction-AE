package com.github.rtabc.instruction_ae.datagen.model;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.init.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraftforge.client.model.generators.ItemModelProvider;
import net.minecraftforge.common.data.ExistingFileHelper;

public class ModItemModelProvider extends ItemModelProvider {
    public ModItemModelProvider(PackOutput output, ExistingFileHelper existingFileHelper) {
        super(output, InstructionAE.MODID, existingFileHelper);
    }

    @Override
    protected void registerModels() {
        basicItem(ModItems.INSTRUCTION_MEMORY.get());
        basicItem(ModItems.INSTRUCTION_MEMORY_CARD.get());
    }
}
