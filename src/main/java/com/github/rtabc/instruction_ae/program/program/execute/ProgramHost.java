package com.github.rtabc.instruction_ae.program.program.execute;

import appeng.api.networking.IInWorldGridNodeHost;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The block entity view a program runtime needs.
 *
 * <p>This is the only block-entity contract the runtime, registry and context depend on. A
 * concrete block entity keeps its own menu, inventory, upgrades and AE node; it only has to
 * expose the program state and the grid access used here.</p>
 */
public interface ProgramHost extends IInWorldGridNodeHost {

    /** Level the host is in; null while it is not attached to a world. */
    Level getLevel();

    BlockPos getBlockPos();

    boolean isRemoved();

    /** Current program text, exactly as stored on the program carrier. */
    String getProgramText();

    /** Language id of the current program, e.g. {@code "JavaScript"}. */
    String getProgramLang();

    /** True when the current program text passed the language's syntax check. */
    boolean isProgramValid();

    /** Bumped whenever the program text is recompiled, so the runtime knows to rebuild. */
    int getProgramRevision();

    /** True when the host has power and a channel, i.e. scripts may run. */
    boolean isGridActive();

    /** Labels used by the world lookup API. The returned tag may be read, not modified. */
    CompoundTag getLabels();

    Player getOwnerPlayer();

    ProgramExecutionBudget getBudget();
}
