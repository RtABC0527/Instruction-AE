package com.github.rtabc.instruction_ae.program.services.program.execute;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;

@FunctionalInterface
public interface ProgramExecutor {
    void execute(ProgramContext ctx) throws ProgramException;
}
