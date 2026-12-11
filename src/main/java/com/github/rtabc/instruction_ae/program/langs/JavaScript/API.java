package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramStopException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import org.graalvm.polyglot.HostAccess;
import org.graalvm.polyglot.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

/**
 * The {@code API} object scripts see.
 *
 * <p>It is rebuilt for every dispatch so that every call sees the current level, labels and
 * budget. Handlers registered through {@link #on} live in the session's
 * {@link HandlerRegistry}, which outlives these objects.</p>
 */
public class API {
    private static final Logger log = LoggerFactory.getLogger(API.class);
    private final ProgramContext ctx;
    private final HandlerRegistry registry;

    @HostAccess.Export public final WorldAPI world;
    @HostAccess.Export public final IOAPI IO;
    @HostAccess.Export public final MEAPI ME;
    @HostAccess.Export public final ResourceAPI resource;
    @HostAccess.Export public final TransConfigAPI transcfg;

    public API(ProgramContext ctx) {
        this(ctx, null);
    }

    public API(ProgramContext ctx, HandlerRegistry registry) {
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

    @HostAccess.Export
    public void log(String message) {log.info(message);}//TODO Show it to player

    // --- event registration -------------------------------------------------

    /** {@code API.on("tick", fn)}: run on every event of the topic. */
    @HostAccess.Export
    public Object on(String topic, Value handler) {
        return register(topic, HandlerRegistry.EVERY_EVENT, handler, false);
    }

    /** {@code API.on("tick", 20, fn)}: run when the game time is a multiple of the interval. */
    @HostAccess.Export
    public Object on(String topic, int intervalTicks, Value handler) {
        return register(topic, intervalTicks, handler, false);
    }

    /** {@code API.once("tick", fn)}: run once, then forget the handler. */
    @HostAccess.Export
    public Object once(String topic, Value handler) {
        return register(topic, HandlerRegistry.EVERY_EVENT, handler, true);
    }

    /** {@code API.off(handle)}: remove a previously registered handler. */
    @HostAccess.Export
    public void off(HandlerRegistry.Handler handle) {
        if (registry != null && handle != null) {
            registry.unregister(handle);
        }
    }

    private Object register(String topic, int intervalTicks, Value handler, boolean once) {
        if (registry == null) {
            throw new IllegalStateException(
                    "API.on is only available when the program registers handlers at top level");
        }
        if (topic == null || topic.isEmpty()) {
            throw new IllegalArgumentException("API.on needs a topic, e.g. API.on(\"tick\", fn)");
        }
        if (handler == null || !handler.canExecute()) {
            throw new IllegalArgumentException("API.on needs a function, got " + handler);
        }
        return registry.register(topic, intervalTicks, handler, once);
    }
}
