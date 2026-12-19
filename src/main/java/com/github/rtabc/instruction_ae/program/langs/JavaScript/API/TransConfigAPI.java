package com.github.rtabc.instruction_ae.program.langs.JavaScript.API;

import com.github.rtabc.instruction_ae.program.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
import org.graalvm.polyglot.HostAccess;

public class TransConfigAPI {
    private final ProgramContext ctx;

    public TransConfigAPI(ProgramContext ctx) {
        this.ctx = ctx;
    }

    @HostAccess.Export
    public TransferConfig cfg(){
        ctx.budget().checkTime();
        return new TransferConfig();
    }
}
