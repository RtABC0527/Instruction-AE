package com.github.rtabc.instruction_ae.menu;

import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import com.github.rtabc.instruction_ae.blockentity.LogisticsControllerBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraftforge.items.SlotItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class LogisticsControllerMenu extends UpgradeableMenu<LogisticsControllerBlockEntity> {
    private static final Logger log = LoggerFactory.getLogger(LogisticsControllerMenu.class);
    public static final MenuType<LogisticsControllerMenu> MENU_TYPE =
            MenuTypeBuilder.create(
                LogisticsControllerMenu::new,
                LogisticsControllerBlockEntity.class
        ).build("logistics_controller");

    public LogisticsControllerMenu(int id, Inventory inv, LogisticsControllerBlockEntity host) {
        super(MENU_TYPE, id, inv, host);
    }

    @Override
    protected void setupInventorySlots() {
        this.addSlot(
                new SlotItemHandler(getHost().getItemHandler(), 0, 80, 47),
                SlotSemantics.STORAGE
        );
    }
}
