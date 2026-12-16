package com.javanibble.identity;

import java.time.Instant;
import java.util.Objects;

/**
 * A session was closed. Sent as {@code SessionEnded}, template id 4: the only message with no var data, so its
 * length is fixed.
 *
 * @param sessionId the session
 * @param at        when it ended
 */
public record SessionEnded(long sessionId, Instant at) implements IdentityEvent {

    public SessionEnded {
        at = Instant.ofEpochMilli(Objects.requireNonNull(at, "at").toEpochMilli());
    }
}
