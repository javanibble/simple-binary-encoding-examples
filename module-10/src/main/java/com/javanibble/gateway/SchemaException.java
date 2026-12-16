package com.javanibble.gateway;

/**
 * Thrown when a schema or a serialized IR cannot be turned into an {@code Ir}.
 * <p>
 * The SBE parser throws plain {@code Exception}, {@code IllegalArgumentException} or {@code IllegalStateException}
 * depending on the options (Module 10.5). Wrapping them in one unchecked type keeps the gateway's callers simple,
 * while {@link #getCause()} still shows the parser's own message.
 */
public final class SchemaException extends RuntimeException {

    public SchemaException(String message, Throwable cause) {
        super(message, cause);
    }
}
