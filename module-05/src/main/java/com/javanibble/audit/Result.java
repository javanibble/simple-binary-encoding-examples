package com.javanibble.audit;

/**
 * How an audited action ended. Sent as the generated {@code Outcome} enum.
 */
public enum Result {
    SUCCESS,
    DENIED,
    ERROR
}
