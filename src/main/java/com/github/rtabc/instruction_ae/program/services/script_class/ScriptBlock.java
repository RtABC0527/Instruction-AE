package com.github.rtabc.instruction_ae.program.services.script_class;

import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import com.github.rtabc.instruction_ae.program.services.storage.StoragePort;
import com.github.rtabc.instruction_ae.program.services.transfer.PortCache;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraftforge.registries.ForgeRegistries;
import org.graalvm.polyglot.HostAccess;

import java.util.Optional;

public class ScriptBlock implements StoragePort {
    private final ProgramContext ctx;
    private final BlockPos pos;
    private final int x,y,z;
    private final String blockID, blockEntityType;
    private final String[] tags;

    public ScriptBlock(ProgramContext ctx, BlockPos pos){
        this.x = pos.getX();
        this.y = pos.getY();
        this.z = pos.getZ();
        this.pos = pos.immutable();
        this.ctx = ctx;
        Level level = ctx.level();

        BlockState blockState = level.getBlockState(pos);
        ResourceLocation blockKey = ForgeRegistries.BLOCKS.getKey(blockState.getBlock());
        this.blockID = blockKey!=null?blockKey.toString():"";

        BlockEntity blockEntity = level.getBlockEntity(pos);
        ResourceLocation beKey = blockEntity!=null?ForgeRegistries.BLOCK_ENTITY_TYPES.getKey(blockEntity.getType()):null;
        this.blockEntityType = beKey!=null?beKey.toString():"";

        this.tags  = blockState.getTags()
                .map(t -> t.location().toString())
                .toArray(String[]::new);
    }

    @HostAccess.Export
    public int getX() {
        return x;
    }

    @HostAccess.Export
    public int getY() {
        return y;
    }

    @HostAccess.Export
    public int getZ() {
        return z;
    }

    @HostAccess.Export
    public String getBlockID() {
        return blockID;
    }

    @HostAccess.Export
    public String getBlockEntityType() {
        return blockEntityType;
    }

    @HostAccess.Export
    public String[] getTags() {
        return tags.clone();
    }

    @HostAccess.Export
    @Override
    public String toString() {
        return "%s@%d,%d,%d".formatted(blockID,x,y,z);
    }

    @HostAccess.Export
    @Override
    public String describe() {
        return toString();
    }

    @Override
    public Optional<ResourcePort> openPort(Level level, ResourceType type,
                                           TransferOptions options, PortCache cache) {
        return Optional.ofNullable(cache.get(level, pos, type, options));
    }
}
