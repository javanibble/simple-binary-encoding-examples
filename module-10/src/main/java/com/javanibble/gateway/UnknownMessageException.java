package com.javanibble.gateway;

/**
 * Thrown when the header names a schema or a template the gateway's IR does not describe.
 * <p>
 * Without this check {@code ir.getMessage(id)} returns {@code null} and the on-the-fly decoder fails with a bare
 * {@code NullPointerException}, which is the trap Module 10.4 shows in {@code JsonPrinter}.
 */
public final class UnknownMessageException extends RuntimeException {

    private final int schemaId;
    private final int templateId;

    public UnknownMessageException(int schemaId, int templateId) {
        super("Unknown message: schemaId=" + schemaId + ", templateId=" + templateId);
        this.schemaId = schemaId;
        this.templateId = templateId;
    }

    public int schemaId() {
        return schemaId;
    }

    public int templateId() {
        return templateId;
    }
}
