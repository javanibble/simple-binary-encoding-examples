package com.javanibble.audit;

/**
 * Thrown when an audit event's signature does not match its bytes: the message was changed after it was signed,
 * or it was signed with another key (Module 5.3).
 */
public class TamperedEventException extends RuntimeException {

    private final long eventId;

    public TamperedEventException(long eventId) {
        super("Signature check failed for audit event " + eventId);
        this.eventId = eventId;
    }

    public long getEventId() {
        return eventId;
    }
}
