package com.javanibble.identity;

import java.time.Instant;
import java.util.Objects;

/**
 * A sign-in attempt was refused. Sent as {@code LoginFailed}, template id 2.
 *
 * @param at       when the attempt was made
 * @param reason   why it was refused
 * @param username the name that was tried; ASCII, 1 to 254 characters
 */
public record LoginFailed(Instant at, Reason reason, String username) implements IdentityEvent {

    public LoginFailed {
        at = Instant.ofEpochMilli(Objects.requireNonNull(at, "at").toEpochMilli());
        Objects.requireNonNull(reason, "reason");
        Usernames.requireValid(username);
    }

    public enum Reason {
        BAD_PASSWORD,
        ACCOUNT_LOCKED,
        UNKNOWN_USER
    }
}
