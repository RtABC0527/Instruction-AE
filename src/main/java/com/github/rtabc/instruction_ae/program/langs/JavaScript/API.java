package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramStopException;
import org.graalvm.polyglot.HostAccess;

public class API {
    private final ProgramContext ctx;

    @HostAccess.Export public final WorldAPI world;
    @HostAccess.Export public final IOAPI IO;
    @HostAccess.Export public final MEAPI ME;
    @HostAccess.Export public final ResourceAPI resource;
    @HostAccess.Export public final TransConfigAPI transcfg;

    public API(ProgramContext ctx){
        this.ctx      = ctx;
        this.world    = new WorldAPI(ctx);
        this.IO       = new IOAPI(ctx);
        this.ME       = new MEAPI(ctx);
        this.resource = new ResourceAPI(ctx);
        this.transcfg = new TransConfigAPI(ctx);
    }

    @HostAccess.Export
    public void stop(){
        throw new ProgramStopException("Script stopped");
    }
}
