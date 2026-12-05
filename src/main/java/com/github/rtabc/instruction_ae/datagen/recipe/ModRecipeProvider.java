package com.github.rtabc.instruction_ae.datagen.recipe;

import appeng.api.util.AECableType;
import appeng.core.definitions.AEBlocks;
import appeng.core.definitions.AEItems;
import com.github.rtabc.instruction_ae.InstructionAE;
import com.github.rtabc.instruction_ae.init.ModBlocks;
import com.github.rtabc.instruction_ae.init.ModItems;
import net.minecraft.data.PackOutput;
import net.minecraft.data.recipes.*;
import net.minecraft.resources.ResourceLocation;
import net.minecraftforge.common.crafting.conditions.IConditionBuilder;
import org.jetbrains.annotations.NotNull;

import java.util.function.Consumer;

public class ModRecipeProvider extends RecipeProvider implements IConditionBuilder {
    public ModRecipeProvider(PackOutput pOutput) {
        super(pOutput);
    }

    @Override
    protected void buildRecipes(@NotNull Consumer<FinishedRecipe> pWriter) {
        ShapedRecipeBuilder.shaped(RecipeCategory.BUILDING_BLOCKS, ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get())
                .pattern("ABA")
                .pattern("CDC")
                .pattern("EEE")
                .define('A', AEItems.CALCULATION_PROCESSOR)
                .define('B', AEItems.ENGINEERING_PROCESSOR)
                .define('C', AEItems.CERTUS_QUARTZ_CRYSTAL_CHARGED)
                .define('D', AEItems.LOGIC_PROCESSOR)
                .define('E', AEBlocks.SKY_STONE_BLOCK)
                .unlockedBy(getHasName(AEBlocks.CONTROLLER), has(AEBlocks.CONTROLLER))
                .save(pWriter);

        ShapedRecipeBuilder.shaped(RecipeCategory.MISC, ModItems.INSTRUCTION_MEMORY.get(), 2)
                .pattern("  A")
                .pattern(" B ")
                .pattern("A  ")
                .define('A', AEItems.CALCULATION_PROCESSOR)
                .define('B', AEItems.ENGINEERING_PROCESSOR)
                .unlockedBy(getHasName(AEBlocks.CONTROLLER), has(AEBlocks.CONTROLLER))
                .save(pWriter);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.INSTRUCTION_MEMORY.get(), 1)
                .requires(ModItems.INSTRUCTION_MEMORY.get(), 1)
                .unlockedBy(getHasName(AEBlocks.CONTROLLER), has(AEBlocks.CONTROLLER))
                .save(pWriter, ResourceLocation.fromNamespaceAndPath(InstructionAE.MODID, "clear_nbt/instruction_memory"));

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.INSTRUCTION_MEMORY_CARD.get(), 1)
                .requires(AEItems.MEMORY_CARD, 1)
                .requires(AEItems.ENGINEERING_PROCESSOR, 2)
                .unlockedBy(getHasName(AEBlocks.CONTROLLER), has(AEBlocks.CONTROLLER))
                .save(pWriter);

        ShapelessRecipeBuilder.shapeless(RecipeCategory.MISC, ModItems.INSTRUCTION_MEMORY_CARD.get(), 1)
                .requires(ModItems.INSTRUCTION_MEMORY_CARD.get(), 1)
                .unlockedBy(getHasName(AEBlocks.CONTROLLER), has(AEBlocks.CONTROLLER))
                .save(pWriter, ResourceLocation.fromNamespaceAndPath(InstructionAE.MODID, "clear_nbt/instruction_memory_card"));
    }
}
