package com.javanibble.identity;

import java.time.Instant;
import java.util.Objects;

/**
 * A user signed in and a session started. Sent as {@code LoginSucceeded}, template id 1.
 *
 * @param userId    the user
 * @param sessionId the new session
 * @param at        when the login happened
 * @param username  the name the user signed in with; ASCII, 1 to 254 characters
 */
public record LoginSucceeded(long userId, long sessionId, Instant at, String username) implements IdentityEvent {

    public LoginSucceeded {
        at = Instant.ofEpochMilli(Objects.requireNonNull(at, "at").toEpochMilli());
        Usernames.requireValid(username);
    }
}
