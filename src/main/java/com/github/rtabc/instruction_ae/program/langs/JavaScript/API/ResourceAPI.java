package com.github.rtabc.instruction_ae.program.langs.JavaScript.API;

import com.github.rtabc.instruction_ae.program.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceParserRegistries;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceKey;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceType;
import com.github.rtabc.instruction_ae.program.services.resource.energy.EnergyResourceKey;
import org.graalvm.polyglot.HostAccess;

public class ResourceAPI {
    private final ProgramContext ctx;
    public ResourceAPI(ProgramContext ctx) {
        this.ctx = ctx;
    }

    @HostAccess.Export
    public ResourceStack item(String path, int amount){
        ctx.budget().checkTime();
        if (amount <= 0) throw new IllegalArgumentException("Amount must >0");
        return resource(ResourceType.ITEM, path, amount);
    }

    @HostAccess.Export
    public ResourceStack fluid(String path, int amount){
        ctx.budget().checkTime();
        if (amount <= 0) throw new IllegalArgumentException("Amount must >0");
        return resource(ResourceType.FLUID, path, amount);
    }

    @HostAccess.Export
    public ResourceStack energy(int amount) {
        ctx.budget().checkTime();
        if (amount <= 0) throw new IllegalArgumentException("Amount must >0");
        return new ResourceStack(EnergyResourceKey.INSTANCE, amount);
    }

    @HostAccess.Export
    public ResourceStack resource(String fullPath, int amount){
        ctx.budget().checkTime();
        if (amount <= 0) throw new IllegalArgumentException("Amount must >0");
        ResourceKey key = ResourceParserRegistries.parseFullID(fullPath);
        if(key == null) throw new IllegalArgumentException("Unknown resource location: " + fullPath);
        return new ResourceStack(key, amount);
    }

    @HostAccess.Export
    public ResourceStack resource(String type, String path, long amount) {
        ctx.budget().checkTime();
        return resource(ResourceType.byId(type), path, amount);
    }

    private ResourceStack resource(ResourceType type, String path, long amount) {
        ctx.budget().checkTime();
        if(amount <= 0) throw new IllegalArgumentException("Amount must >0");
        ResourceKey key = ResourceParserRegistries.parse(type, path);
        if(key == null) throw new IllegalArgumentException("Unknown resource location: " + path);
        ResourceStack stack = new ResourceStack(key, amount);
        return stack.isEmpty() ? null : stack;
    }
}
