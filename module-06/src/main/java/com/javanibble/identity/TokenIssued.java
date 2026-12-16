package com.javanibble.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * An OAuth access token was issued. Sent as {@code TokenIssued}, template id 3.
 *
 * @param userId    the user the token acts for
 * @param at        when it was issued
 * @param expiresIn how long it is valid, in whole seconds, at most about 136 years (uint32)
 * @param scopes    what it may be used for; at least one
 * @param tokenId   the token's id (never the token itself); ASCII
 */
public record TokenIssued(long userId, Instant at, Duration expiresIn, Set<Scope> scopes, String tokenId)
    implements IdentityEvent {

    public TokenIssued {
        at = Instant.ofEpochMilli(Objects.requireNonNull(at, "at").toEpochMilli());
        Objects.requireNonNull(expiresIn, "expiresIn");
        Objects.requireNonNull(scopes, "scopes");
        Objects.requireNonNull(tokenId, "tokenId");
        if (expiresIn.isNegative() || expiresIn.isZero() || expiresIn.toNanosPart() != 0) {
            throw new IllegalArgumentException("expiresIn must be a positive number of whole seconds: " + expiresIn);
        }
        if (scopes.isEmpty()) {
            throw new IllegalArgumentException("a token needs at least one scope");
        }
        if (tokenId.isBlank()) {
            throw new IllegalArgumentException("tokenId must not be blank");
        }
        scopes = Set.copyOf(EnumSet.copyOf(scopes));
    }

    public Instant expiresAt() {
        return at.plus(expiresIn);
    }

    public enum Scope {
        ACCOUNTS_READ,
        PAYMENTS_WRITE,
        CONSENTS_MANAGE
    }
}
