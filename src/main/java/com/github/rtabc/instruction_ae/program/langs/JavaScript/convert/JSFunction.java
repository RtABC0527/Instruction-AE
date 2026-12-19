package com.github.rtabc.instruction_ae.program.langs.JavaScript.convert;

import com.github.rtabc.instruction_ae.program.program.convert.ProgramFunction;
import org.graalvm.polyglot.Value;
import org.jetbrains.annotations.Nullable;


public class JSFunction implements ProgramFunction {
    private final Value function;

    public JSFunction(Value function) {
        this.function = function;
    }

    @Override
    public @Nullable Object execute(Object... args) {
        return function.execute(args);
    }
}
