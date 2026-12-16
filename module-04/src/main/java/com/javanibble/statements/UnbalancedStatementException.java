package com.javanibble.statements;

/**
 * Thrown when a statement's closing balance is not its opening balance plus its entries.
 * <p>
 * The check runs when a {@link Statement} is created, so a statement decoded from a message whose group was
 * written or read wrongly fails loudly instead of showing wrong numbers (Module 4.3).
 */
public class UnbalancedStatementException extends IllegalArgumentException {

    private final long expectedClosingCents;
    private final long actualClosingCents;

    public UnbalancedStatementException(long expectedClosingCents, long actualClosingCents) {
        super("Closing balance " + actualClosingCents + " does not match opening balance plus entries: "
            + expectedClosingCents);
        this.expectedClosingCents = expectedClosingCents;
        this.actualClosingCents = actualClosingCents;
    }

    public long getExpectedClosingCents() {
        return expectedClosingCents;
    }

    public long getActualClosingCents() {
        return actualClosingCents;
    }
}
