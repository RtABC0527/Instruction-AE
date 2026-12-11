package com.github.rtabc.instruction_ae.program.langs.JavaScript;

import com.github.rtabc.instruction_ae.program.services.program.ProgramLanguage;
import com.github.rtabc.instruction_ae.program.services.program.ProgramSession;
import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import net.minecraft.network.chat.Component;
import org.graalvm.polyglot.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeoutException;
import java.util.function.Supplier;

public class JavaScriptLanguage implements ProgramLanguage {
    private static final Logger LOGGER = LoggerFactory.getLogger(JavaScriptLanguage.class);

    private static final Engine ENGINE = Engine.newBuilder().build();

    /**
     * {@link HostAccess#EXPLICIT} on its own does not let scripts index Java arrays: both
     * {@code blocks[0]} and {@code blocks.length} come back undefined. Keep the explicit member
     * whitelist and only open array/list element access, which grants no method calls.
     */
    private static final HostAccess HOST_ACCESS = HostAccess.newBuilder(HostAccess.EXPLICIT)
            .allowArrayAccess(true)
            .allowListAccess(true)
            .build();

    static final ScheduledExecutorService WATCHDOG =
        Executors.newSingleThreadScheduledExecutor(r ->{
            Thread t = new Thread(r, "iae-script-watchdog");
            t.setDaemon(true);
            return t;
        });

    @Override
    public String getID() {
        return "JavaScript";
    }

    @Override
    public String getFileSuffix() {
        return ".js";
    }

    @Override
    public Component getDisplayName() {
        return Component.literal("JavaScript");
    }

    @Override
    public void validate(String program) throws ProgramException {
        compileSource(program);
    }

    @Override
    public ProgramSession openSession(String program, Supplier<ProgramContext> contexts) throws ProgramException {
        return JavaScriptSession.open(program, contexts);
    }

    /** Parses the program once; execution is always driven by a {@link ProgramSession}. */
    static Source compileSource(String program) throws ProgramException {
        if(program == null || program.isBlank()) throw new ProgramException("Empty program");

        final Source source;

        try {
            source = Source.newBuilder(
                    "js",
                    program,
                    "instruction_ae_program.js"
            ).build();
        } catch (Exception e) {
            throw new ProgramException("Failed to create JavaScript source: " + e.getMessage());
        }

        try (Context context = createContext()) {
            context.parse(source);
        } catch (PolyglotException e) {
            throw new ProgramException(
                    "JavaScript syntax error: " + formatError(e)
            );
        }

        return source;
    }

    static void interruptQuietly(Context context, long maxMillis) {
        try {
            context.interrupt(Duration.ofMillis(1));
        } catch (TimeoutException e) {
            LOGGER.warn("Script over {}ms, interrupt requested.", maxMillis);
        } catch (IllegalStateException ignored) {
            // context closed
        }
    }

    static Context createContext() {
        return Context.newBuilder("js")
                .engine(ENGINE)
                .allowHostAccess(HOST_ACCESS)
                .allowHostClassLookup(className -> false)
                .allowIO(false)
                .allowCreateThread(false)
                .allowNativeAccess(false)
                .build();
    }

    static String formatError(PolyglotException e) {
        StringBuilder message = new StringBuilder(e.getMessage());
        if (e.getSourceLocation() != null) {
            message.append(" (line ")
                    .append(e.getSourceLocation().getStartLine())
                    .append(", column ")
                    .append(e.getSourceLocation().getStartColumn())
                    .append(")");
        }
        return message.toString();
    }
}
