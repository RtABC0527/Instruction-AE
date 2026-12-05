package com.github.rtabc.instruction_ae.datagen.tag;

import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.init.ModBlocks;
import net.minecraft.core.HolderLookup;
import net.minecraft.data.PackOutput;
import net.minecraft.tags.BlockTags;
import net.minecraftforge.common.data.BlockTagsProvider;
import net.minecraftforge.common.data.ExistingFileHelper;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.concurrent.CompletableFuture;

public class ModBlockTagProvider extends BlockTagsProvider {
    public ModBlockTagProvider(PackOutput output, CompletableFuture<HolderLookup.Provider> lookupProvider, @Nullable ExistingFileHelper existingFileHelper) {
        super(output, lookupProvider, InstructionAE.MODID, existingFileHelper);
    }

    @Override
    protected void addTags(HolderLookup.@NotNull Provider pProvider) {
        tag(BlockTags.MINEABLE_WITH_PICKAXE)
                .add(ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get());

        tag(BlockTags.NEEDS_IRON_TOOL)
                .add(ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get());
    }
}
