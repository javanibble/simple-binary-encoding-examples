package com.javanibble.module_09.support;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;

import com.javanibble.oauth.AccessToken;

/**
 * Sample tokens and buffers for the Module 9 tests.
 */
public final class SampleTokens {

    public static final Instant ISSUED_AT = Instant.parse("2026-01-15T09:30:00Z");

    private SampleTokens() {
    }

    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    /** A DPoP token for a mobile banking app: two scopes, one audience. */
    public static AccessToken mobileApp() {
        return new AccessToken(9001L, 42L, ISSUED_AT, Duration.ofMinutes(10), AccessToken.Kind.DPOP, true,
            List.of("accounts:read", "payments:write"), List.of("https://api.bank.example"), "user:jane");
    }
}
