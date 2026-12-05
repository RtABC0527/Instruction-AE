package com.github.rtabc.instruction_ae.program.services.program;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramContext;
import net.minecraft.network.chat.Component;

import java.util.function.Supplier;

public interface ProgramLanguage {
    String getID();
    String getFileSuffix();
    Component getDisplayName();

    /**
     * Parses the program to surface syntax errors. Never executes anything.
     *
     * @throws ProgramException when the program cannot be parsed
     */
    void validate(String program) throws ProgramException;

    /**
     * Opens the program: it is evaluated once and may register event handlers.
     *
     * @param contexts supplies a fresh {@link ProgramContext} for setup and for every dispatch
     */
    ProgramSession openSession(String program, Supplier<ProgramContext> contexts) throws ProgramException;
}
