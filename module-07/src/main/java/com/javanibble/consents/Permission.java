package com.javanibble.consents;

/**
 * What a third-party provider may do. {@link #INITIATE_PAYMENTS} arrived with schema version 1 (Module 7.4).
 */
public enum Permission {
    READ_ACCOUNTS,
    READ_BALANCES,
    READ_TRANSACTIONS,
    INITIATE_PAYMENTS
}
