package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.resource.resource.ResourceStack;
import com.github.rtabc.instruction_ae.program.services.storage.StoragePort;
import com.github.rtabc.instruction_ae.program.services.transfer.PortCache;
import com.github.rtabc.instruction_ae.program.services.transfer.ResourcePort;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfig;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferConfigs;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferExecutor;
import com.github.rtabc.instruction_ae.program.services.transfer.TransferOptions;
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
    public TransferResult transfer(StoragePort src, StoragePort dst, ResourceStack stack, Object cfg) {
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfigs.from(cfg);
        return run(stack, config, TransferOptions.of(config),
                Collections.singletonList(src), Collections.singletonList(dst));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort[] srcs, StoragePort dst, ResourceStack stack, Object cfg) {
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfigs.from(cfg);
        return run(stack, config, TransferOptions.of(config),
                asList(srcs), Collections.singletonList(dst));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort src, StoragePort[] dsts, ResourceStack stack, Object cfg) {
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfigs.from(cfg);
        return run(stack, config, TransferOptions.of(config),
                Collections.singletonList(src), asList(dsts));
    }

    @HostAccess.Export
    public TransferResult transfer(StoragePort[] srcs, StoragePort[] dsts, ResourceStack stack, Object cfg) {
        Optional<TransferResult> pre = precheck(stack);
        if (pre.isPresent()) {
            return pre.get();
        }
        TransferConfig config = TransferConfigs.from(cfg);
        return run(stack, config, TransferOptions.of(config), asList(srcs), asList(dsts));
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
                               TransferConfig cfg,
                               TransferOptions options,
                               List<StoragePort> sources,
                               List<StoragePort> targets) {
        List<ResourcePort> srcPorts = new ArrayList<>(sources.size());
        for (StoragePort port : sources) {
            ResourceResult opened = open(port, stack, options);
            if (opened.error() != null) {
                return TransferResult.failed(stack, cfg, opened.error());
            }
            srcPorts.add(opened.port());
        }

        List<ResourcePort> dstPorts = new ArrayList<>(targets.size());
        for (StoragePort port : targets) {
            ResourceResult opened = open(port, stack, options);
            if (opened.error() != null) {
                return TransferResult.failed(stack, cfg, opened.error());
            }
            dstPorts.add(opened.port());
        }

        TransferPlan plan = TransferPlanner.plan(stack, srcPorts, dstPorts, options, ctx.budget(), random);
        return TransferExecutor.execute(plan, stack, options, ctx.budget(), cfg);
    }

    private ResourceResult open(StoragePort port, ResourceStack stack, TransferOptions options) {
        if (port == null) {
            return new ResourceResult(null, "Null port");
        }
        Optional<ResourcePort> opened = port.openPort(ctx.level(), stack.getType(), options, portCache);
        if (opened.isEmpty()) {
            return new ResourceResult(null, "Untransferrable port: " + port.describe());
        }
        return new ResourceResult(opened.get(), null);
    }

    private static List<StoragePort> asList(StoragePort[] ports) {
        if (ports == null) {
            return List.of();
        }
        List<StoragePort> list = new ArrayList<>(ports.length);
        for (StoragePort port : ports) {
            list.add(port);
        }
        return list;
    }

    private record ResourceResult(ResourcePort port, String error) {
    }
}
