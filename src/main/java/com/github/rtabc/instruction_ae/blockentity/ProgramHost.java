package com.github.rtabc.instruction_ae.blockentity;

import appeng.api.config.AccessRestriction;
import appeng.api.config.Actionable;
import appeng.api.config.PowerMultiplier;
import appeng.api.config.PowerUnits;
import appeng.api.networking.IGrid;
import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.energy.IAEPowerStorage;
import appeng.api.networking.energy.IEnergyService;
import appeng.capabilities.Capabilities;
import com.github.rtabc.instruction_ae.item.Memory;
import com.github.rtabc.instruction_ae.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.execute.ProgramExecutionBudget;
import com.github.rtabc.instruction_ae.program.langs.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.langs.ProgramLanguage;
import com.github.rtabc.instruction_ae.program.runtime.ProgramRuntimeRegistry;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.common.capabilities.Capability;
import net.minecraftforge.common.capabilities.ForgeCapabilities;
import net.minecraftforge.common.util.LazyOptional;
import net.minecraftforge.energy.IEnergyStorage;
import org.jetbrains.annotations.NotNull;
import org.jetbrains.annotations.Nullable;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.UUID;

/**
 * Base block entity for a block that executes an instruction program.
 *
 * <p>The host owns the shared program state (text, language, revision, labels, owner, budget)
 * and the runtime registration. A concrete block entity keeps its menu, inventory, upgrades and
 * AE grid node; it only has to expose the grid and implement the grid hooks below.</p>
 */
public abstract class ProgramHost extends BlockEntity implements IInWorldGridNodeHost, IAEPowerStorage {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramHost.class);

    /** Default machine cache, matching AE2's {@code AEBasePoweredBlockEntity} default. */
    private static final double DEFAULT_MAX_POWER = 10000.0;

    private String programText = "";
    private String programLang = "";
    private CompoundTag labels = new CompoundTag();
    private boolean programValid;
    private int programRevision;
    private ProgramExecutionBudget budget = new ProgramExecutionBudget.Builder().build();
    private UUID owner;

    /** AE consumed for each program event dispatched to a topic with a handler. */
    private double executionPowerCost;

    /** Internal AE power cache, separate from the network's shared storage. */
    private double internalCurrentPower;
    private double internalMaxPower = DEFAULT_MAX_POWER;
    private double pendingInternalCurrentPower;
    private boolean powerLoadPending;
    private final IEnergyStorage forgeEnergyAdapter;
    private LazyOptional<IEnergyStorage> forgeEnergyAdapterOptional;

    protected ProgramHost(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
        this.forgeEnergyAdapter = new ForgeEnergyAdapter();
        this.forgeEnergyAdapterOptional = LazyOptional.of(() -> this.forgeEnergyAdapter);
    }

    public String getProgramText() {
        return programText;
    }

    public String getProgramLang() {
        return programLang;
    }

    public CompoundTag getLabels() {
        return labels;
    }

    /** True when the current program text passed the language's syntax check. */
    public boolean isProgramValid() {
        return programValid;
    }

    /** Bumped whenever the program text is recompiled, so the runtime knows to rebuild. */
    public int getProgramRevision() {
        return programRevision;
    }

    public ProgramExecutionBudget getBudget() {
        return budget;
    }

    /** True when the host has power and a channel, i.e. scripts may run. */
    public abstract boolean isGridActive();

    protected final void setBudget(ProgramExecutionBudget budget) {
        this.budget = budget;
    }

    /** AE consumed by one program event (usually a tick event) dispatched to a handled topic. */
    public double getExecutionPowerCost() {
        return executionPowerCost;
    }

    protected final void setExecutionPowerCost(double cost) {
        this.executionPowerCost = Math.max(0.0, cost);
    }

    /**
     * Pays for one program event: the internal cache is tried first, then the AE grid covers the
     * remainder. Nothing is consumed when the combined available power is insufficient.
     *
     * @return true when the full cost was paid
     */
    public boolean consumeExecutionPower() {
        double cost = executionPowerCost;
        if (cost <= 0.0) {
            return true;
        }

        double fromCache = this.extractAEPower(cost, Actionable.SIMULATE, PowerMultiplier.CONFIG);
        double remaining = cost - fromCache;
        IEnergyService energy = remaining > 0.0 ? this.getEnergyService() : null;
        if (remaining > 0.0) {
            if (energy == null) {
                return false;
            }
            double fromGrid = energy.extractAEPower(remaining, Actionable.SIMULATE, PowerMultiplier.CONFIG);
            if (fromCache + fromGrid < cost - 1e-6) {
                return false;
            }
        }

        double paid = this.extractAEPower(cost, Actionable.MODULATE, PowerMultiplier.CONFIG);
        double left = cost - paid;
        if (left > 0.0) {
            if (energy == null) {
                return false;
            }
            paid += energy.extractAEPower(left, Actionable.MODULATE, PowerMultiplier.CONFIG);
        }
        return paid >= cost - 1e-6;
    }

    private IEnergyService getEnergyService() {
        IGridNode node = getGridNode(null);
        if (node == null) {
            return null;
        }
        IGrid grid = node.getGrid();
        return grid == null ? null : grid.getEnergyService();
    }

    /**
     * Reads the program from its memory item and recompiles it.
     * Called by concrete hosts when the memory slot changes or when the chunk loads.
     */
    protected final void updateProgramFromMemory(ItemStack memory) {
        programText = Memory.getProgramText(memory);
        programLang = Memory.getProgramLang(memory);
        recompile();
    }

    private void recompile() {
        programValid = false;
        programRevision++;

        ProgramLanguage language = ProgramLangRegistries.byId(programLang);
        if (language == null) {
            return;
        }

        try {
            language.validate(programText);
            programValid = true;
        } catch (ProgramException e) {
            LOG.info(e.getMessage());
        }
    }

    @Override
    public void saveAdditional(@NotNull CompoundTag tag) {
        super.saveAdditional(tag);
        if (labels != null) tag.put("labels", labels);
        if (owner != null) tag.putUUID("owner", owner);
        tag.putDouble("internalCurrentPower", this.getInternalCurrentPower());
    }

    @Override
    public void load(@NotNull CompoundTag tag) {
        super.load(tag);
        labels = tag.getCompound("labels");
        owner = tag.hasUUID("owner") ? tag.getUUID("owner") : null;
        // The concrete host still has to restore its upgrades (and therefore its cache
        // capacity) before this value can be clamped safely.
        pendingInternalCurrentPower = tag.getDouble("internalCurrentPower");
        powerLoadPending = true;
    }

    /**
     * Applies the cached power read from disk. Concrete hosts call this after restoring
     * upgrades and recomputing the cache capacity.
     */
    protected final void applyLoadedPower() {
        if (!powerLoadPending) {
            return;
        }
        powerLoadPending = false;
        this.setInternalCurrentPower(pendingInternalCurrentPower);
    }

    // --- internal AE power cache, modeled after AE2's machine buffer ---------

    public double getInternalCurrentPower() {
        return internalCurrentPower;
    }

    public void setInternalCurrentPower(double power) {
        this.internalCurrentPower = Math.max(0.0, Math.min(power, internalMaxPower));
    }

    public double getInternalMaxPower() {
        return internalMaxPower;
    }

    public void setInternalMaxPower(double maxPower) {
        this.internalMaxPower = Math.max(0.0, maxPower);
        this.internalCurrentPower = Math.min(this.internalCurrentPower, this.internalMaxPower);
    }

    @Override
    public double injectAEPower(double amount, Actionable mode) {
        if (amount <= 0.0) {
            return amount;
        }
        double inserted = Math.min(amount, Math.max(0.0, internalMaxPower - internalCurrentPower));
        if (mode == Actionable.MODULATE) {
            internalCurrentPower += inserted;
        }
        return amount - inserted;
    }

    @Override
    public double extractAEPower(double amount, Actionable mode, PowerMultiplier multiplier) {
        return multiplier.divide(this.extractAEPower(multiplier.multiply(amount), mode));
    }

    /** AE-unit extraction used by the multiplier overload. */
    protected double extractAEPower(double amount, Actionable mode) {
        if (amount <= 0.0) {
            return 0.0;
        }
        double extracted = Math.min(amount, internalCurrentPower);
        if (mode == Actionable.MODULATE) {
            internalCurrentPower -= extracted;
        }
        return extracted;
    }

    @Override
    public double getAEMaxPower() {
        return internalMaxPower;
    }

    @Override
    public double getAECurrentPower() {
        return internalCurrentPower;
    }

    /** Keep the cache local to the machine; the grid does not pool it. */
    @Override
    public boolean isAEPublicPowerStorage() {
        return false;
    }

    @Override
    public AccessRestriction getPowerFlow() {
        return AccessRestriction.READ_WRITE;
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (level == null || level.isClientSide()) {
            return;
        }
        onHostLoad();
        ProgramRuntimeRegistry.register(this);
    }

    @Override
    public void onChunkUnloaded() {
        super.onChunkUnloaded();
        ProgramRuntimeRegistry.unregister(this);
        onHostUnload();
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        ProgramRuntimeRegistry.unregister(this);
        onHostUnload();
        forgeEnergyAdapterOptional.invalidate();
        // Recreate it immediately in case this block entity is reused.
        forgeEnergyAdapterOptional = LazyOptional.of(() -> this.forgeEnergyAdapter);
    }

    /** Create the concrete host's grid node before the runtime is registered. */
    protected void onHostLoad() {
    }

    /** Destroy the concrete host's grid node; implementations must be idempotent. */
    protected void onHostUnload() {
    }

    @SuppressWarnings("unchecked")
    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == Capabilities.IN_WORLD_GRID_NODE_HOST) {
            return Capabilities.IN_WORLD_GRID_NODE_HOST.orEmpty(cap, LazyOptional.of(() -> this));
        }
        if (cap == ForgeCapabilities.ENERGY || cap == Capabilities.FORGE_ENERGY) {
            return (LazyOptional<T>) this.forgeEnergyAdapterOptional;
        }
        return super.getCapability(cap, side);
    }

    /**
     * Replaces the host's labels with the non-empty entries of the given tag.
     *
     * <p>Labels without any block position are dropped and an empty tag is ignored entirely, so
     * right-clicking a host with a blank card can never wipe the stored labels.</p>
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
        if (owner == null) return null;
        if (!(level instanceof ServerLevel serverLevel)) return null;
        return serverLevel.getPlayerByUUID(owner);
    }

    public void setOwnerPlayer(Player player) {
        this.owner = player.getUUID();
    }

    /**
     * Forge Energy face of the internal cache. Like an AE2 machine, it accepts FE and does not
     * expose the cache as an external power source.
     */
    private final class ForgeEnergyAdapter implements IEnergyStorage {

        @Override
        public int receiveEnergy(int maxReceive, boolean simulate) {
            double offeredAe = PowerUnits.FE.convertTo(PowerUnits.AE, maxReceive);
            double overflowAe = ProgramHost.this.injectAEPower(
                    offeredAe, simulate ? Actionable.SIMULATE : Actionable.MODULATE);
            double overflowFe = PowerUnits.AE.convertTo(PowerUnits.FE, overflowAe);
            return (int) (maxReceive - overflowFe);
        }

        @Override
        public int extractEnergy(int maxExtract, boolean simulate) {
            return 0;
        }

        @Override
        public int getEnergyStored() {
            return (int) Math.floor(PowerUnits.AE.convertTo(PowerUnits.FE,
                    ProgramHost.this.getAECurrentPower()));
        }

        @Override
        public int getMaxEnergyStored() {
            return (int) Math.floor(PowerUnits.AE.convertTo(PowerUnits.FE,
                    ProgramHost.this.getAEMaxPower()));
        }

        @Override
        public boolean canExtract() {
            return false;
        }

        @Override
        public boolean canReceive() {
            return true;
        }
    }
}
