package com.github.rtabc.instruction_ae.blockentity;

import appeng.api.networking.GridFlags;
import appeng.api.networking.GridHelper;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IManagedGridNode;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.github.rtabc.instruction_ae.init.ModBlockEntities;
import com.github.rtabc.instruction_ae.init.ModBlocks;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.menu.LogisticsControllerMenu;
import com.github.rtabc.instruction_ae.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.runtime.TickSchedule;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;

import java.util.EnumSet;

public class LogisticsControllerBlockEntity
        extends ProgramHost
        implements IUpgradeableObject
{
    public static final int MEMORY_SLOT = 0;
    public static final int MAX_UPGRADE_SLOTS = 8;

    private static final double BASE_POWER_USAGE = 20.0; // AE per game tick
    private static final double BASE_MAX_POWER = 10000.0; // AE

    private final IUpgradeInventory upgradeInventory = UpgradeInventories.forMachine(
            ModBlocks.LOGISTICS_CONTROLLER.get(),
            MAX_UPGRADE_SLOTS,
            this::onUpgradesChanged
    );

    private final ItemStackHandler itemHandler = new ItemStackHandler(1){
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot == 0) return stack.is(ModItems.MEMORY.get());
            return false;
        }

        @Override
        public int getSlotLimit(int slot) {
            if (slot == 0) return 1;
            return super.getSlotLimit(slot);
        }

        @Override
        protected void onContentsChanged(int slot) {
            if(slot == MEMORY_SLOT) {
                updateProgramFromMemory(this.getStackInSlot(MEMORY_SLOT));
            }
            super.onContentsChanged(slot);
            setChanged();
        }
    };

    public LogisticsControllerBlockEntity(BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.LOGISTICS_CONTROLLER_BLOCK_ENTITY.get(), pPos, pBlockState);
        this.updatePowerStats();
    }

    public ItemStackHandler getItemHandler() {
        return itemHandler;
    }

    @Override
    public boolean isGridActive() {
        return mainGridNode != null && mainGridNode.isActive();
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("inventory", itemHandler.serializeNBT());
        upgradeInventory.writeToNBT(tag, "upgradeInventory");
    }

    @Override
    public void load(@NotNull CompoundTag pTag) {
        super.load(pTag);
        itemHandler.deserializeNBT(pTag.getCompound("inventory"));
        upgradeInventory.readFromNBT(pTag, "upgradeInventory");
        onUpgradesChanged();
        applyLoadedPower();
        updateProgramFromMemory(itemHandler.getStackInSlot(MEMORY_SLOT));
    }

    //About Menu
    public void openMenu(Player player) {
        MenuOpener.open(LogisticsControllerMenu.MENU_TYPE,player, MenuLocators.forBlockEntity(this));
    }

    //About AE
    private IManagedGridNode mainGridNode;
    private IManagedGridNode getMainGridNode() {
        if(mainGridNode == null){
            mainGridNode = GridHelper.createManagedNode(this,this::onNodeChange)
                    .addService(IAEPowerStorage.class, this)
                    .setInWorldNode(true)
                    .setExposedOnSides(EnumSet.allOf(Direction.class))
                    .setIdlePowerUsage(0)
                    .setFlags(GridFlags.REQUIRE_CHANNEL)
                    .setVisualRepresentation(new ItemStack(ModBlocks.LOGISTICS_CONTROLLER.get()));
        }
        return mainGridNode;
    }

    private void onNodeChange(LogisticsControllerBlockEntity be, IGridNode iGridNode) {
    }

    @Override
    public @Nullable IGridNode getGridNode(Direction direction) {
        return getMainGridNode().getNode();
    }

    @Override
    public AECableType getCableConnectionType(Direction dir) {
        return AECableType.GLASS;
    }

    @Override
    protected void onHostLoad() {
        getMainGridNode().create(level, getBlockPos());
    }

    @Override
    protected void onHostUnload() {
        if (mainGridNode == null) return;
        mainGridNode.destroy();
    }

    @Override
    public IUpgradeInventory getUpgrades() {
        return upgradeInventory;
    }

    private void onUpgradesChanged() {
        this.setChanged();
        if(level != null && !level.isClientSide()){
            level.sendBlockUpdated(getBlockPos(),getBlockState(),getBlockState(),3);
        }

        this.setBudget(new ProgramExecutionBudget.Builder()
                .maxMillis(10 + this.getInstalledUpgrades(AEItems.SPEED_CARD))
                .maxOperations(200 + 10L * this.getInstalledUpgrades(AEItems.SPEED_CARD)).build());
        this.updatePowerStats();
    }

    /**
     * Energy cards lower the per-run cost and increase the internal cache:
     * cost = 20 AE/tick × 0.5^cards × 20 ticks, capacity = 10000 AE × 2^cards.
     */
    private void updatePowerStats() {
        int energyCards = this.getInstalledUpgrades(AEItems.ENERGY_CARD);
        double factor = Math.pow(0.5, energyCards);
        this.setExecutionPowerCost(BASE_POWER_USAGE * factor * TickSchedule.PERIOD_TICKS);
        this.setInternalMaxPower(BASE_MAX_POWER * Math.pow(2.0, energyCards));
    }
}
