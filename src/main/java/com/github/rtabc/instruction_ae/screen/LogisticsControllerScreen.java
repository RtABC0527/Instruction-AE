package com.github.rtabc.instruction_ae.screen;

import appeng.client.gui.implementations.UpgradeableScreen;
import appeng.client.gui.style.ScreenStyle;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.menu.LogisticsControllerMenu;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.item.ItemStack;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import static com.github.rtabc.instruction_ae.blockentity.LogisticsControllerBlockEntity.MEMORY_SLOT;

public class LogisticsControllerScreen extends UpgradeableScreen<LogisticsControllerMenu> {
    private static final Logger log = LoggerFactory.getLogger(LogisticsControllerScreen.class);

    public LogisticsControllerScreen(LogisticsControllerMenu menu, Inventory inv, Component title, ScreenStyle style) {
        super(menu,inv,title, style);
        addSwitchButton();
    }

    private void addSwitchButton(){
        for (ProgramLanguage programLang : ProgramLangRegistries.all()) {
            String lang = programLang.getID();
            this.widgets.addButton(
                    "switch_%s".formatted(lang),
                    Component.translatable("gui.instruction_ae.button.logistics_controller.switch_%s".formatted(lang)),
                    () -> {
                        if (minecraft != null) {
                            ItemStack item = menu.getHost().getItemHandler().getStackInSlot(MEMORY_SLOT);
                            if (minecraft.player != null) {
                                if (item.isEmpty() || !item.is(ModItems.MEMORY.get())) {
                                    minecraft.player.sendSystemMessage(Component.translatable("error.instruction_ae.no_memory"));
                                    return;
                                }
                                if (!item.getOrCreateTag().getString("lang").isEmpty() && !item.getOrCreateTag().getString("lang").equals(lang)) {
                                    minecraft.player.sendSystemMessage(Component.translatable("warn.instruction_ae.incorrect_lang", item.getOrCreateTag().getString("lang")));
                                    return;
                                }
                            }
                            minecraft.setScreen(new ProgramScreen(
                                    this,
                                    menu.getHost().getBlockPos(),
                                    item.getOrCreateTag().getString("text"),
                                    programLang
                            ));
                        }
                    });
        }
    }
}