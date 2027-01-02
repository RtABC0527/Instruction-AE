package com.github.rtabc.instruction_ae.program.langs.JavaScript.API;

import com.github.rtabc.instruction_ae.program.event.EventConfig;
import com.github.rtabc.instruction_ae.program.event.EventRegistry;
import com.github.rtabc.instruction_ae.program.exceptions.ProgramStopException;
import com.github.rtabc.instruction_ae.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.langs.JavaScript.convert.JSFunction;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;

/**
 * The {@code API} object scripts see.
 *
 * <p>It is rebuilt for every dispatch so that every call sees the current level, labels and
 * budget. Handlers registered through {@link #on} live in the session's
 * {@link EventRegistry}, which outlives these objects.</p>
 */
public class API {
    private final ProgramContext ctx;
    private final EventRegistry registry;

    @HostAccess.Export public final WorldAPI world;
    @HostAccess.Export public final IOAPI IO;
    @HostAccess.Export public final MEAPI ME;
    @HostAccess.Export public final ResourceAPI resource;
    @HostAccess.Export public final TransConfigAPI transcfg;

    public API(ProgramContext ctx) {
        this(ctx, null);
    }

    public API(ProgramContext ctx, EventRegistry registry) {
        this.ctx      = ctx;
        this.registry = registry;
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

    /** Writes to the server log through the context, so the log-line budget applies. */
    @HostAccess.Export
    public void log(String message) {
        ctx.budget().checkTime();
        ctx.log(message);
    }//TODO Show it to player

    // --- event registration -------------------------------------------------

    /** {@code API.on("tick", fn)}: run on every event of the topic. */
    @HostAccess.Export
    public Object on(String topic, Value handler) {
        return register(topic, EventRegistry.EVERY_EVENT, handler, false);
    }

    /**
     * {@code API.on("tick", { interval: 5 }, fn)}: run on every Nth event of the topic, where
     * {@code interval} counts events. The configuration object may be omitted or null to run on
     * every event.
     */
    @HostAccess.Export
    public Object on(String topic, Object config, Value handler) {
        EventConfig parsed = EventConfig.from(config);
        return register(topic, parsed.getInterval(), handler, false);
    }

    /** {@code API.once("tick", fn)}: run once, then forget the handler. */
    @HostAccess.Export
    public Object once(String topic, Value handler) {
        return register(topic, EventRegistry.EVERY_EVENT, handler, true);
    }

    /** {@code API.off(handle)}: remove a previously registered handler. */
    @HostAccess.Export
    public void off(EventRegistry.EventHandler handle) {
        ctx.budget().checkTime();
        if (registry != null && handle != null) {
            registry.unregister(handle);
        }
    }

    private Object register(String topic, int intervalTicks, Value handler, boolean once) {
        ctx.budget().checkTime();
        if (registry == null) {
            throw new IllegalStateException(
                    "API.on is only available when the program registers handlers at top level");
        }
        if (topic == null || topic.isEmpty()) {
            throw new IllegalArgumentException("API.on needs a topic");
        }
        if (handler == null || !handler.canExecute()) {
            throw new IllegalArgumentException("API.on needs a function, got " + handler);
        }
        return registry.register(topic, intervalTicks, new JSFunction(handler), once);
    }
}
