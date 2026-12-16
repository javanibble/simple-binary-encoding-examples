package com.javanibble.consents;

import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.OptionalInt;
import java.util.Set;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.consents.sbe.ConsentDecoder;
import com.javanibble.consents.sbe.ConsentEncoder;
import com.javanibble.consents.sbe.ConsentStatus;
import com.javanibble.consents.sbe.MessageHeaderDecoder;
import com.javanibble.consents.sbe.MessageHeaderEncoder;
import com.javanibble.consents.sbe.PermissionsDecoder;

/**
 * The current (version 1) codec for {@link Consent}: it always writes version 1, and reads version 0 or 1.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>It wraps the decoder with the block length and version from the header, never its own constants, so the
 *       generated code can tell which fields the sender knew (Module 7.1).</li>
 *   <li>Fields that version 1 added come back as empty optionals from a version 0 message, because the generated
 *       getters return the null value when the acting version is too old (Module 7.1 and 7.3).</li>
 *   <li>It still writes the deprecated {@code channelCode} (as 0), because version 0 consumers expect the
 *       byte to be there: deprecating a field never frees its space (Module 7.4).</li>
 * </ul>
 */
public final class ConsentCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final ConsentEncoder encoder = new ConsentEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final ConsentDecoder decoder = new ConsentDecoder();

    /** Writes the consent as a version 1 message at {@code offset}; returns the number of bytes written. */
    public int encode(Consent consent, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(consent, "consent");
        Objects.requireNonNull(buffer, "buffer");

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .consentId(consent.consentId())
            .customerId(consent.customerId())
            .status(ConsentStatus.valueOf(consent.state().name()))
            .expiresAtEpochMillis(consent.expiresAt().toEpochMilli())
            .channelCode((short) 0)
            .frequencyPerDay(consent.frequencyPerDay().orElse(ConsentEncoder.frequencyPerDayNullValue()))
            .lastActionEpochMillis(consent.lastActionAt()
                .map(Instant::toEpochMilli)
                .orElse(ConsentEncoder.lastActionEpochMillisNullValue()));
        Set<Permission> permissions = consent.permissions();
        encoder.permissions().clear()
            .readAccounts(permissions.contains(Permission.READ_ACCOUNTS))
            .readBalances(permissions.contains(Permission.READ_BALANCES))
            .readTransactions(permissions.contains(Permission.READ_TRANSACTIONS))
            .initiatePayments(permissions.contains(Permission.INITIATE_PAYMENTS));

        ConsentEncoder.AccountsEncoder accounts = encoder.accountsCount(consent.accounts().size());
        for (ConsentAccount account : consent.accounts()) {
            accounts.next().iban(account.iban()).currency(account.currency().orElse(""));
        }
        encoder.tppName(consent.tppName()).redirectUri(consent.redirectUri().orElse(""));

        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** Reads a version 0 or version 1 consent at {@code offset}. */
    public Consent decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder); // block length and version come from the header

        long consentId = decoder.consentId();
        long customerId = decoder.customerId();
        ConsentState state = ConsentState.valueOf(decoder.status().name());
        Set<Permission> permissions = permissions(decoder.permissions());
        Instant expiresAt = Instant.ofEpochMilli(decoder.expiresAtEpochMillis());
        int frequency = decoder.frequencyPerDay();
        long lastAction = decoder.lastActionEpochMillis();

        List<ConsentAccount> accounts = new ArrayList<>();
        for (ConsentDecoder.AccountsDecoder account : decoder.accounts()) {
            String currency = account.currency(); // "" when the sender's version had no currency
            accounts.add(new ConsentAccount(account.iban(), currency.isEmpty() ? Optional.empty() : Optional.of(currency)));
        }
        String tppName = decoder.tppName();
        String redirectUri = decoder.redirectUri(); // "" when the sender's version had no redirectUri

        return new Consent(consentId, customerId, state, permissions, expiresAt,
            frequency == ConsentDecoder.frequencyPerDayNullValue() ? OptionalInt.empty() : OptionalInt.of(frequency),
            lastAction == ConsentDecoder.lastActionEpochMillisNullValue()
                ? Optional.empty() : Optional.of(Instant.ofEpochMilli(lastAction)),
            accounts, tppName, redirectUri.isEmpty() ? Optional.empty() : Optional.of(redirectUri));
    }

    private static Set<Permission> permissions(PermissionsDecoder decoder) {
        EnumSet<Permission> permissions = EnumSet.noneOf(Permission.class);
        if (decoder.readAccounts()) {
            permissions.add(Permission.READ_ACCOUNTS);
        }
        if (decoder.readBalances()) {
            permissions.add(Permission.READ_BALANCES);
        }
        if (decoder.readTransactions()) {
            permissions.add(Permission.READ_TRANSACTIONS);
        }
        if (decoder.initiatePayments()) {
            permissions.add(Permission.INITIATE_PAYMENTS);
        }
        return permissions;
    }
}
