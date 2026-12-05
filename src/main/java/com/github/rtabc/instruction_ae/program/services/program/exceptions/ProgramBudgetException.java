package com.github.rtabc.instruction_ae.program.services.program.exceptions;

/**
 * Exceed budget. extend from{@link ProgramStopException}
 */
public class ProgramBudgetException extends ProgramStopException {
    private final String type;
    private final long limit;
    private final long actual;

    public ProgramBudgetException(String type, long limit, long actual) {
        super("Execution budget exceeded: "+ type
                + " (limit=" + limit + ", actual=" + actual + ")");
        this.type = type;
        this.limit = limit;
        this.actual = actual;
    }

    public String getType() {return type;}
    public long getLimit() { return limit; }
    public long getActual() { return actual; }
}
