package com.javanibble.audit;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;

/**
 * One entry in the audit log: who did what, when, and how it ended. The domain value behind the Module 5 message.
 * <p>
 * Most of it is text of unknown length, which SBE carries as variable-length data after the fixed block
 * (Module 5.1). The actor and the attribute keys must be short ASCII, because their wire type has a one-byte length;
 * the action and the attribute values may be any UTF-8 text (Module 5.4).
 *
 * @param eventId    unique id of the event
 * @param occurredAt when it happened, to the millisecond
 * @param result     how it ended
 * @param actor      who acted, e.g. {@code user:jane}; ASCII, 1 to 254 characters
 * @param action     what they did, in words; any language
 * @param attributes extra facts such as {@code paymentId}; copied in iteration order
 */
public record AuditEvent(
    long eventId,
    Instant occurredAt,
    Result result,
    String actor,
    String action,
    SequencedMap<String, String> attributes) {

    public static final int MAX_SHORT_TEXT = 254;

    public AuditEvent {
        Objects.requireNonNull(occurredAt, "occurredAt");
        Objects.requireNonNull(result, "result");
        Objects.requireNonNull(action, "action");
        Objects.requireNonNull(attributes, "attributes");
        requireShortAscii(actor, "actor");
        if (action.isBlank()) {
            throw new IllegalArgumentException("action must not be blank");
        }
        attributes.forEach((key, value) -> {
            requireShortAscii(key, "attribute key");
            Objects.requireNonNull(value, "attribute value");
        });
        occurredAt = Instant.ofEpochMilli(occurredAt.toEpochMilli());
        attributes = Collections.unmodifiableSequencedMap(new LinkedHashMap<>(attributes));
    }

    private static void requireShortAscii(String text, String name) {
        Objects.requireNonNull(text, name);
        if (text.isEmpty() || text.length() > MAX_SHORT_TEXT) {
            throw new IllegalArgumentException(name + " must be 1 to " + MAX_SHORT_TEXT + " characters: " + text.length());
        }
        if (!StandardCharsets.US_ASCII.newEncoder().canEncode(text)) {
            throw new IllegalArgumentException(name + " must be ASCII: " + text);
        }
    }
}
