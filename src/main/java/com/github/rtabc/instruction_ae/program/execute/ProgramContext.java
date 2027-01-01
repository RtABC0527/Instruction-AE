package com.github.rtabc.instruction_ae.program.execute;

import appeng.api.networking.IGridNode;
import appeng.api.storage.MEStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

import java.util.List;


public interface ProgramContext {
    Level level();
    BlockPos pos();
    IGridNode gridNode();
    MEStorage getMEStorage();

    /** get block pos by label stored in machine */
    List<BlockPos> getBlockByLabel(String label);

    /** whether the machine has this label, even when its blocks are not loaded */
    boolean hasLabel(String label);

    /** log */
    void log(String message);

    /** whether program is asked to stop */
    boolean isCancelled();

    Player getOwnerPlayer();

    ProgramExecutionBudget budget();
}
