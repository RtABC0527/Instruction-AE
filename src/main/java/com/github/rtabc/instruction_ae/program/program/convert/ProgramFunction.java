package com.github.rtabc.instruction_ae.program.program.convert;

import org.jetbrains.annotations.Nullable;

public interface ProgramFunction {
    @Nullable Object execute(Object... args);
}
