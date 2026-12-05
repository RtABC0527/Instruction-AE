package com.github.rtabc.instruction_ae.menu;

import appeng.menu.SlotSemantics;
import appeng.menu.implementations.MenuTypeBuilder;
import appeng.menu.implementations.UpgradeableMenu;
import com.github.rtabc.instruction_ae.blockentity.InstructionLogisticsControllerBlockEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.*;
import net.minecraftforge.items.SlotItemHandler;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class InstructionLogisticsControllerMenu extends UpgradeableMenu<InstructionLogisticsControllerBlockEntity> {
    private static final Logger log = LoggerFactory.getLogger(InstructionLogisticsControllerMenu.class);
    public static final MenuType<InstructionLogisticsControllerMenu> MENU_TYPE =
            MenuTypeBuilder.create(
                InstructionLogisticsControllerMenu::new,
                InstructionLogisticsControllerBlockEntity.class
        ).build("instruction_logistics_controller");

    public InstructionLogisticsControllerMenu(int id, Inventory inv, InstructionLogisticsControllerBlockEntity host) {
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
