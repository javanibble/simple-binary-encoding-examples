package com.javanibble.gateway;

import java.util.List;

/**
 * What the SBE parser said about a schema.
 *
 * @param accepted whether the parser returned a schema
 * @param messages every {@code ERROR:} and {@code WARNING:} line the parser printed, in order
 * @param outcome  {@code "accepted"}, or the message of the exception that rejected the schema
 */
public record ValidationReport(boolean accepted, List<String> messages, String outcome) {

    public ValidationReport {
        messages = List.copyOf(messages);
    }
}
