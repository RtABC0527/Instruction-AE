package com.github.rtabc.instruction_ae.program.services.program.execute;

import appeng.api.networking.IGridNode;
import appeng.api.networking.IInWorldGridNodeHost;
import appeng.api.networking.storage.IStorageService;
import appeng.api.storage.MEStorage;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

public class ProgramContextImpl<T extends BlockEntity & IInWorldGridNodeHost> implements ProgramContext {
    private static final Logger log = LoggerFactory.getLogger(ProgramContextImpl.class);
    private final T be;
    private final CompoundTag labels;
    private final Player owner;
    private final ProgramExecutionBudget budget;

    public ProgramContextImpl(T be, CompoundTag labels, Player owner, ProgramExecutionBudget budget) {
        this.be = be;
        this.labels = labels;
        this.owner = owner;
        this.budget = budget==null? new ProgramExecutionBudget.Builder().build() :budget;
    }

    @Override
    public Level level() { return be.getLevel(); }

    @Override
    public BlockPos pos() {
        return be.getBlockPos();
    }

    @Override
    public IGridNode gridNode() {
        return be.getGridNode(null);
    }

    @Override
    public MEStorage getMEStorage() {
        IGridNode gridNode = gridNode();
        if(gridNode == null || gridNode.getGrid()==null) return null;
        IStorageService storageService = gridNode.getGrid().getStorageService();
        if(storageService == null) return null;
        return storageService.getInventory();
    }

    @Override
    public List<BlockPos> getBlockByLabel(String label) {
        if(label == null||labels==null||label.isBlank()) return List.of();
        return List.of(
                Arrays.stream(labels.getLongArray(label))
                        .mapToObj(BlockPos::of)
                        .toArray(BlockPos[]::new)
                );
    }

    @Override
    public void log(String message) {
        budget.consumeLog();
        log.info(message);
    }

    @Override
    public boolean isCancelled() {
        return budget.remainingMillis()<=0;
    }

    @Override
    public Player getOwnerPlayer() {
        return this.owner;
    }

    @Override
    public ProgramExecutionBudget budget() {
        return budget;
    }
}
