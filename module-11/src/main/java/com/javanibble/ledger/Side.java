package com.javanibble.ledger;

/**
 * Which way money moves for the account: a credit adds to its balance, a debit takes away.
 * <p>
 * The wire uses the generated {@code EntrySide} char enum; keeping a domain enum separate means the
 * domain never depends on generated code (Module 11.1).
 */
public enum Side {
    DEBIT,
    CREDIT;

    /** The amount as it changes the balance: positive for a credit, negative for a debit. */
    public long signed(long amountCents) {
        return this == CREDIT ? amountCents : -amountCents;
    }
}
