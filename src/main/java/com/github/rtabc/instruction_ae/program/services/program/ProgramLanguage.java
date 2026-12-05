package com.github.rtabc.instruction_ae.program.services.program;

import com.github.rtabc.instruction_ae.program.services.program.exceptions.ProgramException;
import com.github.rtabc.instruction_ae.program.services.program.execute.ProgramExecutor;
import net.minecraft.network.chat.Component;

public interface ProgramLanguage {
    String getID();
    String getFileSuffix();
    Component getDisplayName();

    ProgramExecutor compile(String program) throws ProgramException;
}
