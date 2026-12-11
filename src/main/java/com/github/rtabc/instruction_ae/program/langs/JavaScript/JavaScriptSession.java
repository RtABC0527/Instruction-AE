package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.event.ProgramEvent;
import com.github.rtabc.instruction_ae.program.services.program.ProgramSession;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import org.graalvm.polyglot.Context;
import org.graalvm.polyglot.PolyglotException;
import org.graalvm.polyglot.Source;
import org.graalvm.polyglot.Value;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.util.Set;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;

/**
 * A JavaScript program that is evaluated once and then fed events.
 *
 * <p>This is what makes {@code let count = 0} survive across ticks: the Graal context is kept
 * alive between dispatches. It is closed on program change, block removal or interruption.</p>
 *
 * <p>All methods must be called on the server thread; Graal contexts are not thread safe.</p>
 */
public final class JavaScriptSession implements ProgramSession {

    private static final Logger LOG = LoggerFactory.getLogger(JavaScriptSession.class);

    /** Extra time granted on top of the budget before the watchdog interrupts. */
    private static final long INTERRUPT_GRACE_MILLIS = 200L;

    private final Context context;
    private final Value eventFactory;
    private final HandlerRegistry registry;

    private boolean closed;

    private JavaScriptSession(Context context, Value eventFactory, HandlerRegistry registry) {
        this.context = context;
        this.eventFactory = eventFactory;
        this.registry = registry;
    }

    /**
     * Evaluates the program once and returns the session.
     *
     * <p>Handlers registered during this evaluation are what {@link #isStateful()} reports;
     * the runtime uses that to tell event mode from legacy mode.</p>
     */
    public static JavaScriptSession open(String program, Supplier<ProgramContext> contexts)
            throws ProgramException {

        Source source = JavaScriptLanguage.compileSource(program);
        Context context = JavaScriptLanguage.createContext();

        try {
            HandlerRegistry registry = new HandlerRegistry();
            context.getBindings("js").putMember("API", new API(contexts.get(), registry));
            context.eval(source);

            Value factory = context.eval("js",
                    "(t, g, s) => ({ type: t, gameTime: g, sequence: s })");
            return new JavaScriptSession(context, factory, registry);
        } catch (PolyglotException e) {
            closeQuietly(context);
            throw new ProgramException("Program setup failed: " + JavaScriptLanguage.formatError(e));
        } catch (RuntimeException e) {
            closeQuietly(context);
            throw new ProgramException("Program setup failed: " + e.getMessage());
        }
    }

    @Override
    public boolean isStateful() {
        return !registry.isEmpty();
    }

    @Override
    public Set<String> subscribedTopics() {
        return registry.topics();
    }

    @Override
    public boolean isUsable() {
        return !closed;
    }

    @Override
    public void dispatch(ProgramContext programContext, ProgramEvent event) throws ProgramException {
        if (closed) {
            throw new ProgramException("Program session is already closed");
        }

        // A fresh API per dispatch so every call reads the current budget and labels.
        this.context.getBindings("js").putMember("API", new API(programContext, registry));

        Value payload;
        try {
            payload = eventFactory.execute(event.topic(), event.gameTime(), event.sequence());
        } catch (PolyglotException e) {
            throw new ProgramException("Cannot build event payload: " + JavaScriptLanguage.formatError(e));
        }

        long maxMillis = programContext.budget().maxMillis;
        ScheduledFuture<?> timer = null;
        if (maxMillis > 0) {
            timer = JavaScriptLanguage.WATCHDOG.schedule(
                    () -> JavaScriptLanguage.interruptQuietly(this.context, maxMillis),
                    maxMillis + INTERRUPT_GRACE_MILLIS,
                    TimeUnit.MILLISECONDS);
        }

        try {
            for (HandlerRegistry.Handler handler : registry.matching(event.topic(), event.gameTime())) {
                try {
                    handler.function().execute(payload);
                } catch (PolyglotException e) {
                    if (e.isInterrupted()) {
                        // An interrupted context may be unusable; drop it and let the runtime
                        // rebuild on the next tick instead of dispatching into a dead context.
                        close();
                        throw new ProgramException("Execution interrupted after " + maxMillis + "ms");
                    }
                    throw new ProgramException("Handler for '" + event.topic()
                            + "' failed: " + JavaScriptLanguage.formatError(e));
                }

                if (handler.isOnce()) {
                    registry.unregister(handler);
                }
            }
        } finally {
            if (timer != null) {
                timer.cancel(false);
            }
        }
    }

    @Override
    public void close() {
        if (closed) {
            return;
        }
        closed = true;
        try {
            context.close();
        } catch (RuntimeException e) {
            LOG.warn("Failed to close program session: {}", e.getMessage());
        }
    }

    private static void closeQuietly(Context context) {
        try {
            context.close(true);
        } catch (RuntimeException e) {
            LOG.warn("Failed to close a broken program context: {}", e.getMessage());
        }
    }
}
