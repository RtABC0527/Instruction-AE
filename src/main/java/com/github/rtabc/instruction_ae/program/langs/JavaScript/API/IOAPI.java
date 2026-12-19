package com.github.rtabc.instruction_ae.program.langs.JavaScript.API;

import com.github.rtabc.instruction_ae.program.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.storage.StoragePort;
import com.github.rtabc.instruction_ae.program.services.transfer.PortCache;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferExecutor;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferPlan;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferPlanner;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferResult;
import org.graalvm.polyglot.HostAccess;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.Random;

/**
 * IO entry point for scripts.
 *
 * <p>The config argument is a plain object, e.g.
 * {@code { batchMax: 8, insertSide: "up" }}; a {@link TransferConfig} from
 * {@code API.transcfg.cfg()} is still accepted. Passing {@code null} means "all defaults".</p>
 *
 * <p>All four overloads run "parse config -> open ports -> plan -> execute".</p>
 */
public class IOAPI {

    private final ProgramContext ctx;
    private final PortCache portCache = new PortCache();
    private final Random random = new Random();

    public IOAPI(ProgramContext ctx) {
        this.ctx = ctx;
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort src, StoragePort dst, Object s, Object cfg) {
        ResourceStack stack = ResourceStack.from(s);
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfig.from(cfg);
        return run(stack, config,
                Collections.singletonList(src), Collections.singletonList(dst));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort[] srcs, StoragePort dst, Object s, Object cfg) {
        ResourceStack stack = ResourceStack.from(s);
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfig.from(cfg);
        return run(stack, config,
                asList(srcs), Collections.singletonList(dst));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort src, StoragePort[] dsts, Object s, Object cfg) {
        ResourceStack stack = ResourceStack.from(s);
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfig.from(cfg);
        return run(stack, config,
                Collections.singletonList(src), asList(dsts));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort[] srcs, StoragePort[] dsts, Object s, Object cfg) {
        ResourceStack stack = ResourceStack.from(s);
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfig.from(cfg);
        return run(stack, config, asList(srcs), asList(dsts));
    }

    /**
     * Validates budget and resource before a transfer starts.
     *
     * @return empty when the transfer may proceed; present when it has to fail right away
     */
    private Optional<TransferResult> precheck(ResourceStack stack) {
        ctx.budget().checkTime();
        ctx.budget().consumeOperation();

        if (stack == null || stack.isEmpty()) {
            return Optional.of(TransferResult.failed(null, null, "Invalid resource stack"));
        }
        return Optional.empty();
    }

    private TransferResult run(ResourceStack stack,
                               TransferConfig config,
                               List<StoragePort> sources,
                               List<StoragePort> targets) {
        List<ResourcePort> srcPorts = new ArrayList<>(sources.size());
        for (StoragePort port : sources) {
            ResourceResult opened = open(port, stack, config);
            if (opened.error() != null) {
                return TransferResult.failed(stack, config, opened.error());
            }
            srcPorts.add(opened.port());
        }

        List<ResourcePort> dstPorts = new ArrayList<>(targets.size());
        for (StoragePort port : targets) {
            ResourceResult opened = open(port, stack, config);
            if (opened.error() != null) {
                return TransferResult.failed(stack, config, opened.error());
            }
            dstPorts.add(opened.port());
        }

        TransferPlan plan = TransferPlanner.plan(stack, srcPorts, dstPorts, config, ctx.budget(), random);
        return TransferExecutor.execute(plan, stack, config, ctx.budget());
    }

    private ResourceResult open(StoragePort port, ResourceStack stack, TransferConfig config) {
        if (port == null) {
            return new ResourceResult(null, "Null port");
        }
        Optional<ResourcePort> opened = port.openPort(ctx.level(), stack.getType(), config, portCache);
        return opened.map(resourcePort -> new ResourceResult(resourcePort, null)).orElseGet(() -> new ResourceResult(null, "Untransferrable port: " + port.describe()));
    }

    private static List<StoragePort> asList(StoragePort[] ports) {
        if (ports == null) {
            return List.of();
        }
        List<StoragePort> list = new ArrayList<>(ports.length);
        Collections.addAll(list, ports);
        return list;
    }

    private record ResourceResult(ResourcePort port, String error) {
    }
}
