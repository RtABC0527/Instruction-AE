package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.script_class.ScriptMEStorage;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import org.graalvm.polyglot.HostAccess;

public class MEAPI {
    private final ProgramContext ctx;
    private final ScriptMEStorage storage;
    public MEAPI(ProgramContext ctx) {
        this.ctx = ctx;
        this.storage = ctx.getMEStorage() == null?null:new ScriptMEStorage(ctx.getMEStorage());
    }

    @HostAccess.Export
    public boolean isConnected() {
        ctx.budget().checkTime();
        return storage != null;
    }

    @HostAccess.Export
    public long getCount(String id){
        ctx.budget().checkTime();
        if(storage == null) return 0;
        return storage.getCount(id);
    }

    @HostAccess.Export
    public boolean has(String id){
        ctx.budget().checkTime();
        if(storage == null) return false;
        return storage.has(id);
    }
}
