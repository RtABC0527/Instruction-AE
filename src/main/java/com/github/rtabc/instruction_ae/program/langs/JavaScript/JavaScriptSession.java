package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.event.EventRegistry;
import com.github.rtabc.instruction_ae.program.event.ProgramEvent;
import com.github.rtabc.instruction_ae.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.exceptions.ProgramStopException;
import com.github.rtabc.instruction_ae.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.langs.JavaScript.API.API;
import com.github.rtabc.instruction_ae.program.langs.ProgramSession;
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
    private static final long INTERRUPT_GRACE_MILLIS = 20L;

    private final Context context;
    private final Value eventFactory;
    private final EventRegistry registry;

    private boolean closed;

    private JavaScriptSession(Context context, Value eventFactory, EventRegistry registry) {
        this.context = context;
        this.eventFactory = eventFactory;
        this.registry = registry;
    }

    /**
     * Evaluates the program once and returns the session.
     *
     * <p>Handlers registered during this evaluation are what {@link #isStateful()} reports;
     * the runtime uses that to tell event mode from legacy mode.</p>
     *
     * <p>Setup is an execution like any other: the budget is reset and the same watchdog
     * guards it. Without that, {@code while (true) {}} at the top level would hang the server
     * thread before a session ever exists.</p>
     */
    public static JavaScriptSession open(String program, Supplier<ProgramContext> contexts)
            throws ProgramException {

        Source source = JavaScriptLanguage.compileSource(program);
        Context context = JavaScriptLanguage.createContext();

        ProgramContext setupContext = contexts.get();
        setupContext.budget().reset();
        long maxMillis = setupContext.budget().maxMillis;
        ScheduledFuture<?> timer = armWatchdog(context, maxMillis);

        try {
            EventRegistry registry = new EventRegistry();
            context.getBindings("js").putMember("API", new API(setupContext, registry));
            context.eval(source);

            Value factory = context.eval("js",
                    "(t, g, s) => ({ type: t, gameTime: g, sequence: s })");
            return new JavaScriptSession(context, factory, registry);
        } catch (PolyglotException e) {
            closeQuietly(context);
            if (e.isInterrupted()) {
                throw new ProgramException("Program setup interrupted after " + maxMillis + "ms");
            }
            throw new ProgramException("Program setup failed: " + JavaScriptLanguage.formatError(e));
        } catch (RuntimeException e) {
            closeQuietly(context);
            throw new ProgramException("Program setup failed: " + e.getMessage());
        } finally {
            if (timer != null) {
                timer.cancel(false);
            }
        }
    }

    /**
     * Same watchdog policy for setup and for every dispatch: fire at {@code budget + grace}.
     *
     * @return null when the budget is unlimited, in which case nothing interrupts the script
     */
    private static ScheduledFuture<?> armWatchdog(Context context, long maxMillis) {
        if (maxMillis <= 0) {
            return null;
        }
        return JavaScriptLanguage.WATCHDOG.schedule(
                () -> JavaScriptLanguage.interruptQuietly(context, maxMillis),
                maxMillis + INTERRUPT_GRACE_MILLIS,
                TimeUnit.MILLISECONDS);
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
        ScheduledFuture<?> timer = armWatchdog(this.context, maxMillis);

        try {
            for (EventRegistry.EventHandler eventHandler : registry.matching(event.topic())) {
                // A once-handler must not be retried forever when its execution fails.
                if (eventHandler.isOnce()) {
                    registry.unregister(eventHandler);
                }
                try {
                    eventHandler.function().execute(payload);
                } catch (PolyglotException e) {
                    if (e.isInterrupted()) {
                        // An interrupted context may be unusable; drop it and let the runtime
                        // rebuild on the next tick instead of dispatching into a dead context.
                        close();
                        throw new ProgramException("Execution interrupted after " + maxMillis + "ms");
                    }
                    Throwable host = e.isHostException() ? e.asHostException() : null;
                    if (host instanceof ProgramStopException) {
                        throw new ProgramException("Execution stopped: " + host.getMessage());
                    }
                    LOG.warn("Handler for '{}' failed: {}", event.topic(),
                            JavaScriptLanguage.formatError(e));
                } catch (RuntimeException e) {
                    if (e instanceof ProgramStopException) {
                        throw new ProgramException("Execution stopped: " + e.getMessage());
                    }
                    LOG.warn("Handler for '{}' failed: {}", event.topic(), e.toString());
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
