package com.github.rtabc.instruction_ae.init;

import appeng.api.upgrades.Upgrades;
import appeng.core.definitions.AEItems;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public class ModUpgrades {

    private static final Logger log = LoggerFactory.getLogger(ModUpgrades.class);

    public static void register() {
        Upgrades.add(AEItems.SPEED_CARD,ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get(),5);
        Upgrades.add(AEItems.ENERGY_CARD,ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get(),3);
    }
}
