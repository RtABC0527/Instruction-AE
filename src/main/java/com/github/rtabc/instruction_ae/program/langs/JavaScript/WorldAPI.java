package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.script_class.ScriptBlock;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import net.minecraft.core.BlockPos;
import org.graalvm.polyglot.HostAccess;

public class WorldAPI {
    private final ProgramContext ctx;
    public WorldAPI(ProgramContext ctx) {
        this.ctx = ctx;
    }

    @HostAccess.Export
    public ScriptBlock[] getBlocksByLabel(String label){
        ctx.budget().checkTime();
        return ctx.getBlockByLabel(label).stream()
                .filter(p -> ctx.level().isLoaded(p))
                .map(p -> new ScriptBlock(ctx, p))
                .toArray(ScriptBlock[]::new);
    }

    @HostAccess.Export
    public ScriptBlock getBlockByXYZ(int x, int y, int z){
        ctx.budget().checkTime();
        BlockPos pos = new BlockPos(x, y, z);
        if(!ctx.level().isLoaded(pos)) return null;
        return new ScriptBlock(ctx, pos);
    }

    @HostAccess.Export
    public boolean isLoaded(int x, int y, int z) {
        ctx.budget().checkTime();
        return ctx.level().isLoaded(new BlockPos(x, y, z));
    }

    @HostAccess.Export
    public String getDimension(){
        ctx.budget().checkTime();
        return ctx.level().dimension().location().toString();
    }

    @HostAccess.Export
    public long getTime(){
        ctx.budget().checkTime();
        return ctx.level().getDayTime() % 24000L;
    }

    @HostAccess.Export
    public long getDays(){
        ctx.budget().checkTime();
        return ctx.level().getDayTime() / 24000L;
    }

    @HostAccess.Export
    public boolean isRaining(){
        ctx.budget().checkTime();
        return ctx.level().isRaining();
    }
}
