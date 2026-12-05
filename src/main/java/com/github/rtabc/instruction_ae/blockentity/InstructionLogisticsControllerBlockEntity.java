package com.github.rtabc.instruction_ae.blockentity;

import appeng.api.networking.*;
import appeng.api.upgrades.IUpgradeInventory;
import appeng.api.upgrades.IUpgradeableObject;
import appeng.api.upgrades.UpgradeInventories;
import appeng.api.util.AECableType;
import appeng.capabilities.Capabilities;
import appeng.core.definitions.AEItems;
import appeng.menu.MenuOpener;
import appeng.menu.locator.MenuLocators;
import com.github.rtabc.instruction_ae.init.ModBlockEntities;
import com.github.rtabc.instruction_ae.init.ModBlocks;
import com.github.rtabc.instruction_ae.init.ModItems;
import com.github.rtabc.instruction_ae.menu.InstructionLogisticsControllerMenu;
import com.github.rtabc.instruction_ae.program.services.program.*;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContextImpl;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutor;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.items.ItemStackHandler;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.EnumSet;
import java.util.Objects;
import java.util.UUID;

import static com.github.rtabc.instruction_ae.item.InstructionMemoryCard.getProgramLang;
import static com.github.rtabc.instruction_ae.item.InstructionMemoryCard.getProgramText;

public class InstructionLogisticsControllerBlockEntity
        extends BlockEntity
        implements IInWorldGridNodeHost, IUpgradeableObject
{
    private static final Logger log = LoggerFactory.getLogger(InstructionLogisticsControllerBlockEntity.class);
    public static final int MEMORY_SLOT = 0;
    public static final int MAX_UPGRADE_SLOTS = 8;


    private final IUpgradeInventory upgradeInventory = UpgradeInventories.forMachine(
            ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get(),
            MAX_UPGRADE_SLOTS,
            this::onUpgradesChanged
    );
    private double powerUsage = 20;

    public String programText = "";
    public String programLang = "";
    public CompoundTag labels = new CompoundTag();

    private ProgramExecutor cachedProgramExecutor;
    private ProgramExecutionBudget budget = new ProgramExecutionBudget.Builder().build();
    private UUID owner;

    private final ItemStackHandler itemHandler = new ItemStackHandler(1){
        @Override
        public boolean isItemValid(int slot, @NotNull ItemStack stack) {
            if (slot == 0) return stack.is(ModItems.INSTRUCTION_MEMORY.get());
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
                cachedProgramExecutor = null;

                programText = getProgramText(this.getStackInSlot(MEMORY_SLOT));
                programLang = getProgramLang(this.getStackInSlot(MEMORY_SLOT));

                try {
                    cachedProgramExecutor = Objects.requireNonNull(ProgramLangRegistries.byId(programLang)).compile(programText);
                } catch (ProgramException | NullPointerException e) {
                    log.info(e.getMessage());
                }
            }
            super.onContentsChanged(slot);
            setChanged();
        }
    };

    public InstructionLogisticsControllerBlockEntity( BlockPos pPos, BlockState pBlockState) {
        super(ModBlockEntities.INSTRUCTION_LOGISTICS_CONTROLLER_BLOCK_ENTITY.get(), pPos, pBlockState);
    }

    public static <T extends BlockEntity> void tick(Level level, BlockPos blockPos, BlockState blockState, T entity) {
        if (level.isClientSide()) return;
        if (! (entity instanceof InstructionLogisticsControllerBlockEntity be )) return;
        if (be.mainGridNode == null || !be.mainGridNode.isActive()) return;
        int phase = Math.floorMod(be.getBlockPos().hashCode(), 20);
        if ((level.getGameTime() + phase) % 20 != 0) return;
        if (be.cachedProgramExecutor == null) return;

        try {
            be.cachedProgramExecutor.execute(new ProgramContextImpl<>(be, be.labels, be.getOwnerPlayer(), be.budget));
        } catch (ProgramException e) {
            log.info(e.getMessage());
        }

        be.setChanged();
    }

    public ItemStackHandler getItemHandler() {
        return itemHandler;
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag tag) {
        super.saveAdditional(tag);
        tag.put("inventory",itemHandler.serializeNBT());
        upgradeInventory.writeToNBT(tag,"upgradeInventory");
        if (labels != null) tag.put("labels", labels);
        if (owner != null) tag.putUUID("owner", owner);
    }

    @Override
    public void load(@NotNull CompoundTag pTag) {
        super.load(pTag);
        itemHandler.deserializeNBT(pTag.getCompound("inventory"));
        upgradeInventory.readFromNBT(pTag,"upgradeInventory");
        onUpgradesChanged();
        labels = pTag.getCompound("labels");
        owner = pTag.getUUID("owner");
        programText = getProgramText(itemHandler.getStackInSlot(MEMORY_SLOT));
        programLang = getProgramLang(itemHandler.getStackInSlot(MEMORY_SLOT));
        try {
            cachedProgramExecutor = Objects.requireNonNull(ProgramLangRegistries.byId(programLang)).compile(programText);
        } catch (ProgramException | NullPointerException e) {
            cachedProgramExecutor = null;
            log.info(e.getMessage());
        }
    }

    //About Menu
    public void openMenu(Player player) {
        MenuOpener.open(InstructionLogisticsControllerMenu.MENU_TYPE,player, MenuLocators.forBlockEntity(this));
    }

    //About AE
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if(cap == Capabilities.IN_WORLD_GRID_NODE_HOST){
            return Capabilities.IN_WORLD_GRID_NODE_HOST.orEmpty(cap, LazyOptional.of(() -> this));
        }
        return super.getCapability(cap, side);
    }

    private IManagedGridNode mainGridNode;
    private IManagedGridNode getMainGridNode() {
        if(mainGridNode == null){
            mainGridNode = GridHelper.createManagedNode(this,this::onNodeChange)
                    .setInWorldNode(true)
                    .setExposedOnSides(EnumSet.allOf(Direction.class))
                    .setIdlePowerUsage(powerUsage)
                    .setFlags(GridFlags.REQUIRE_CHANNEL)
                    .setVisualRepresentation(new ItemStack(ModBlocks.INSTRUCTION_LOGISTICS_CONTROLLER.get()));
        }
        return mainGridNode;
    }

    private void onNodeChange(InstructionLogisticsControllerBlockEntity be, IGridNode iGridNode) {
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
    public void onLoad() {
        super.onLoad();
        if (level == null || level.isClientSide()) return;
        getMainGridNode().create(level,getBlockPos());
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        if(mainGridNode == null) return;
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

        this.budget =  new ProgramExecutionBudget.Builder()
                .maxMillis(10 + this.getInstalledUpgrades(AEItems.SPEED_CARD))
                .maxOperations(200 + 10L * this.getInstalledUpgrades(AEItems.SPEED_CARD)).build();
        this.powerUsage = 20 * Math.pow(0.5, this.getInstalledUpgrades(AEItems.ENERGY_CARD));

        if(mainGridNode == null) return;
        mainGridNode.setIdlePowerUsage(powerUsage);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        if(mainGridNode == null) return;
        mainGridNode.destroy();
    }

    /**
     * Replaces the controller's labels with the non-empty entries of the given tag.
     *
     * <p>Labels without any block position are dropped and an empty tag is ignored entirely, so
     * right-clicking a controller with a blank card can never wipe the stored labels.</p>
     *
     * @return true when the labels were replaced, false when nothing usable was provided
     */
    public boolean setLabels(CompoundTag labels) {
        CompoundTag usable = new CompoundTag();
        if (labels != null) {
            for (String key : labels.getAllKeys()) {
                long[] positions = labels.getLongArray(key);
                if (positions.length > 0) {
                    usable.putLongArray(key, positions);
                }
            }
        }

        if (usable.isEmpty()) {
            return false;
        }

        this.labels = usable;
        setChanged();
        return true;
    }

    public Player getOwnerPlayer() {
        if(owner == null) return null;
        if(!(level instanceof ServerLevel serverLevel)) return null;
        return serverLevel.getPlayerByUUID(owner);
    }
    public void setOwnerPlayer(Player player){this.owner = player.getUUID();}
}
