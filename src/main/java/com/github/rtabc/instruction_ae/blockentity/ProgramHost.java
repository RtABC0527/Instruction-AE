package com.github.rtabc.instruction_ae.blockentity;

import appeng.api.networking.IInWorldGridNodeHost;
import appeng.capabilities.Capabilities;
import com.github.rtabc.instruction_ae.item.Memory;
import com.github.rtabc.instruction_ae.program.program.ProgramLangRegistries;
import com.github.rtabc.instruction_ae.program.program.ProgramLanguage;
import com.github.rtabc.instruction_ae.program.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.program.execute.ProgramExecutionBudget;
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
import net.minecraftforge.common.util.LazyOptional;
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
public abstract class ProgramHost extends BlockEntity implements IInWorldGridNodeHost {

    private static final Logger LOG = LoggerFactory.getLogger(ProgramHost.class);

    private String programText = "";
    private String programLang = "";
    private CompoundTag labels = new CompoundTag();
    private boolean programValid;
    private int programRevision;
    private ProgramExecutionBudget budget = new ProgramExecutionBudget.Builder().build();
    private UUID owner;

    protected ProgramHost(BlockEntityType<?> type, BlockPos pos, BlockState state) {
        super(type, pos, state);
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
    }

    @Override
    public void load(@NotNull CompoundTag tag) {
        super.load(tag);
        labels = tag.getCompound("labels");
        owner = tag.getUUID("owner");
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
    }

    /** Create the concrete host's grid node before the runtime is registered. */
    protected void onHostLoad() {
    }

    /** Destroy the concrete host's grid node; implementations must be idempotent. */
    protected void onHostUnload() {
    }

    @Override
    public @NotNull <T> LazyOptional<T> getCapability(@NotNull Capability<T> cap, @Nullable Direction side) {
        if (cap == Capabilities.IN_WORLD_GRID_NODE_HOST) {
            return Capabilities.IN_WORLD_GRID_NODE_HOST.orEmpty(cap, LazyOptional.of(() -> this));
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
}
