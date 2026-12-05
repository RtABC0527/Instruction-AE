package com.github.rtabc.instruction_ae.program.services.program;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutor;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public interface ProgramLanguage {
    String getID();
    String getFileSuffix();
    Component getDisplayName();

    ProgramExecutor compile(String program) throws ProgramException;

    /**
     * Opens a stateful session: the program is evaluated once and may register event handlers.
     *
     * @param contexts supplies a fresh {@link ProgramContext} for setup and for every dispatch
     * @throws UnsupportedOperationException when the language has no event support
     */
    default ProgramSession openSession(String program, Supplier<ProgramContext> contexts) throws ProgramException {
        throw new UnsupportedOperationException("Language " + getID() + " does not support event handlers");
    }
}
