package com.javanibble.consents;

/**
 * The life-cycle state of a consent. {@link #EXPIRED} arrived with schema version 1, so a version 0 consumer
 * cannot name it (Module 7.4).
 */
public enum ConsentState {
    AWAITING_AUTHORISATION,
    AUTHORISED,
    REVOKED,
    EXPIRED
}
