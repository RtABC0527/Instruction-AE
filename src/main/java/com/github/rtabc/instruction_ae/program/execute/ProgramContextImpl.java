package com.github.rtabc.instruction_ae.program.execute;

import appeng.api.networking.IGridNode;
import appeng.api.networking.storage.IStorageService;
import appeng.api.storage.MEStorage;
import com.github.rtabc.instruction_ae.blockentity.ProgramHost;
import net.minecraft.core.BlockPos;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Arrays;
import java.util.List;

public class ProgramContextImpl implements ProgramContext {
    private static final Logger log = LoggerFactory.getLogger(ProgramContextImpl.class);
    private final ProgramHost host;
    private final ProgramExecutionBudget budget;

    public ProgramContextImpl(ProgramHost host) {
        this.host = host;
        this.budget = host.getBudget();
    }

    @Override
    public Level level() {
        return host.getLevel();
    }

    @Override
    public BlockPos pos() {
        return host.getBlockPos();
    }

    @Override
    public IGridNode gridNode() {
        return host.getGridNode(null);
    }

    @Override
    public MEStorage getMEStorage() {
        IGridNode gridNode = gridNode();
        if (gridNode == null || gridNode.getGrid() == null) return null;
        IStorageService storageService = gridNode.getGrid().getStorageService();
        if (storageService == null) return null;
        return storageService.getInventory();
    }

    @Override
    public List<BlockPos> getBlockByLabel(String label) {
        if (label == null || label.isBlank()) return List.of();
        CompoundTag labels = host.getLabels();
        if (labels == null) return List.of();
        return List.of(
                Arrays.stream(labels.getLongArray(label))
                        .mapToObj(BlockPos::of)
                        .toArray(BlockPos[]::new)
        );
    }

    @Override
    public boolean hasLabel(String label) {
        if (label == null || label.isBlank()) return false;
        CompoundTag labels = host.getLabels();
        return labels != null && labels.contains(label);
    }

    @Override
    public void log(String message) {
        budget.consumeLog();
        log.info(message);
    }

    @Override
    public boolean isCancelled() {
        return budget.remainingMillis() <= 0;
    }

    @Override
    public Player getOwnerPlayer() {
        return host.getOwnerPlayer();
    }

    @Override
    public ProgramExecutionBudget budget() {
        return budget;
    }
}
