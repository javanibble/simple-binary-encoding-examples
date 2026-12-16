package com.javanibble.consents;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

import org.agrona.DirectBuffer;

import com.javanibble.consents.sbe.v0.ConsentDecoder;
import com.javanibble.consents.sbe.v0.ConsentStatus;
import com.javanibble.consents.sbe.v0.MessageHeaderDecoder;
import com.javanibble.consents.sbe.v0.PermissionsDecoder;

/**
 * A consumer that was compiled against schema version 0 and never upgraded: it plays the old side of every
 * compatibility test in Module 7.
 * <p>
 * It uses only the {@code sbe.v0} codecs. Because it wraps with the header's block length, it skips bytes that a
 * newer producer added to the block or to group elements, and because it stops reading after {@code tppName}, it
 * never sees var data added later (Module 7.2 and 7.3). Its codecs were generated with
 * {@code sbe.decode.unknown.enum.values=true}, so a newer enum value arrives as {@code SBE_UNKNOWN} (Module 7.4).
 */
public final class LegacyConsentReader {

    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final ConsentDecoder decoder = new ConsentDecoder();

    public LegacyConsent read(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        long consentId = decoder.consentId();
        long customerId = decoder.customerId();
        ConsentStatus status = decoder.status();
        String state = status == ConsentStatus.SBE_UNKNOWN ? "UNKNOWN" : status.name();
        Set<String> permissions = permissions(decoder.permissions());

        List<String> ibans = new ArrayList<>();
        for (ConsentDecoder.AccountsDecoder account : decoder.accounts()) {
            ibans.add(account.iban());
        }
        String tppName = decoder.tppName();

        return new LegacyConsent(consentId, customerId, state, permissions, ibans, tppName);
    }

    private static Set<String> permissions(PermissionsDecoder decoder) {
        Set<String> names = new HashSet<>();
        if (decoder.readAccounts()) {
            names.add("READ_ACCOUNTS");
        }
        if (decoder.readBalances()) {
            names.add("READ_BALANCES");
        }
        if (decoder.readTransactions()) {
            names.add("READ_TRANSACTIONS");
        }
        return names;
    }
}
