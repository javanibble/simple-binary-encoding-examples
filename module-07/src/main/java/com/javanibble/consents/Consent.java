package com.javanibble.consents;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

/**
 * An open-banking consent as the current (version 1) services see it: the domain value behind the Module 7 message.
 * <p>
 * Every component that schema version 1 added is an {@code Optional}, because a version 1 reader must still accept
 * version 0 messages, which do not carry them (Module 7.1). Nothing in the record says which version it came from;
 * that is the point of compatible evolution.
 *
 * @param consentId       unique id of the consent
 * @param customerId      the customer who gave it
 * @param state           where it is in its life cycle
 * @param permissions     what the provider may do; copied
 * @param expiresAt       when it stops being valid, to the millisecond
 * @param frequencyPerDay how often per day the provider may call, if limited (version 1)
 * @param lastActionAt    when the provider last used it, if ever (version 1)
 * @param accounts        the accounts it covers; copied
 * @param tppName         the third-party provider's name
 * @param redirectUri     where to send the customer after authorisation, if known (version 1)
 */
public record Consent(
    long consentId,
    long customerId,
    ConsentState state,
    Set<Permission> permissions,
    Instant expiresAt,
    OptionalInt frequencyPerDay,
    Optional<Instant> lastActionAt,
    List<ConsentAccount> accounts,
    String tppName,
    Optional<String> redirectUri) {

    public Consent {
        Objects.requireNonNull(state, "state");
        Objects.requireNonNull(permissions, "permissions");
        Objects.requireNonNull(expiresAt, "expiresAt");
        Objects.requireNonNull(frequencyPerDay, "frequencyPerDay");
        Objects.requireNonNull(lastActionAt, "lastActionAt");
        Objects.requireNonNull(tppName, "tppName");
        Objects.requireNonNull(redirectUri, "redirectUri");
        accounts = List.copyOf(Objects.requireNonNull(accounts, "accounts"));
        permissions = permissions.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(permissions));
        expiresAt = Instant.ofEpochMilli(expiresAt.toEpochMilli());
        lastActionAt = lastActionAt.map(at -> Instant.ofEpochMilli(at.toEpochMilli()));
        if (frequencyPerDay.isPresent() && (frequencyPerDay.getAsInt() < 1 || frequencyPerDay.getAsInt() > 65_534)) {
            throw new IllegalArgumentException("frequencyPerDay must be 1 to 65534: " + frequencyPerDay.getAsInt());
        }
        if (tppName.isBlank()) {
            throw new IllegalArgumentException("tppName must not be blank");
        }
    }

    public boolean isUsableAt(Instant now) {
        return state == ConsentState.AUTHORISED && now.isBefore(expiresAt);
    }
}
