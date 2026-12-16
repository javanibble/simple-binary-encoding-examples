package com.javanibble.oauth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

/**
 * An OAuth 2 access token as the authorisation server records it: the domain value behind
 * {@code AccessTokenIssued}.
 * <p>
 * It is mapped to and from the generated DTO rather than straight onto the flyweights, to show what DTOs buy and
 * what they cost (Module 9.2).
 *
 * @param tokenId   unique id of the token
 * @param clientId  the client it was issued to
 * @param issuedAt  when, to the millisecond
 * @param expiresIn how long it is valid, in whole seconds
 * @param kind      bearer or DPoP
 * @param nativeApp true when the client is a native (mobile or desktop) app
 * @param scopes    what it may be used for, at least one; copied
 * @param audiences which APIs accept it; copied
 * @param subject   the user it acts for
 */
public record AccessToken(long tokenId, long clientId, Instant issuedAt, Duration expiresIn, Kind kind,
                          boolean nativeApp, List<String> scopes, List<String> audiences, String subject) {

    public AccessToken {
        Objects.requireNonNull(issuedAt, "issuedAt");
        Objects.requireNonNull(expiresIn, "expiresIn");
        Objects.requireNonNull(kind, "kind");
        Objects.requireNonNull(subject, "subject");
        scopes = List.copyOf(Objects.requireNonNull(scopes, "scopes"));
        audiences = List.copyOf(Objects.requireNonNull(audiences, "audiences"));
        if (scopes.isEmpty()) {
            throw new IllegalArgumentException("a token needs at least one scope");
        }
        if (expiresIn.isNegative() || expiresIn.isZero() || expiresIn.toNanosPart() != 0) {
            throw new IllegalArgumentException("expiresIn must be a positive number of whole seconds: " + expiresIn);
        }
        issuedAt = Instant.ofEpochMilli(issuedAt.toEpochMilli());
    }

    public enum Kind {
        BEARER,
        DPOP
    }
}
