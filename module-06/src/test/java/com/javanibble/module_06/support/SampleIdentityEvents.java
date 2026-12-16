package com.javanibble.module_06.support;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;

import com.javanibble.identity.IdentityEvent;
import com.javanibble.identity.LoginFailed;
import com.javanibble.identity.LoginSucceeded;
import com.javanibble.identity.SessionEnded;
import com.javanibble.identity.TokenIssued;

/**
 * One sample of each identity event, in the order a real session produces them, for the Module 6 tests.
 */
public final class SampleIdentityEvents {

    public static final Instant AT = Instant.parse("2026-01-15T09:30:00Z");

    private SampleIdentityEvents() {
    }

    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    public static LoginFailed wrongPassword() {
        return new LoginFailed(AT, LoginFailed.Reason.BAD_PASSWORD, "jane");
    }

    public static LoginSucceeded login() {
        return new LoginSucceeded(1001L, 77L, AT.plusSeconds(5), "jane");
    }

    public static TokenIssued token() {
        return new TokenIssued(1001L, AT.plusSeconds(6), Duration.ofMinutes(15),
            EnumSet.of(TokenIssued.Scope.ACCOUNTS_READ, TokenIssued.Scope.PAYMENTS_WRITE), "tok-8f2c");
    }

    public static SessionEnded logout() {
        return new SessionEnded(77L, AT.plusSeconds(600));
    }

    /** A failed attempt, a login, a token and a logout. */
    public static List<IdentityEvent> session() {
        return List.of(wrongPassword(), login(), token(), logout());
    }
}
