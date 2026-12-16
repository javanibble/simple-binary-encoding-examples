package com.javanibble.module_07.support;

import java.time.Instant;
import java.util.EnumSet;
import java.util.List;
import java.util.Optional;
import java.util.OptionalInt;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.consents.Consent;
import com.javanibble.consents.ConsentAccount;
import com.javanibble.consents.ConsentState;
import com.javanibble.consents.Permission;
import com.javanibble.consents.sbe.v0.ConsentEncoder;
import com.javanibble.consents.sbe.v0.ConsentStatus;
import com.javanibble.consents.sbe.v0.MessageHeaderEncoder;

/**
 * Sample consents, plus a version 0 producer, for the Module 7 tests.
 */
public final class SampleConsents {

    public static final Instant EXPIRES = Instant.parse("2026-04-15T00:00:00Z");
    public static final Instant LAST_ACTION = Instant.parse("2026-01-15T09:30:00Z");

    private SampleConsents() {
    }

    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    /** A version 1 consent that uses every version 1 feature. */
    public static Consent fullVersion1() {
        return new Consent(5001L, 1001L, ConsentState.AUTHORISED,
            EnumSet.of(Permission.READ_ACCOUNTS, Permission.READ_BALANCES), EXPIRES,
            OptionalInt.of(4), Optional.of(LAST_ACTION),
            List.of(ConsentAccount.of("NL91ABNA0417164300", "EUR"), ConsentAccount.of("GB29NWBK60161331926819", "GBP")),
            "Budget Buddy Ltd", Optional.of("https://budgetbuddy.example/callback"));
    }

    /** The same consent with a state and a permission that only version 1 knows. */
    public static Consent expiredWithPayments() {
        return new Consent(5002L, 1001L, ConsentState.EXPIRED,
            EnumSet.of(Permission.READ_ACCOUNTS, Permission.INITIATE_PAYMENTS), EXPIRES,
            OptionalInt.empty(), Optional.empty(), List.of(ConsentAccount.of("NL91ABNA0417164300", "EUR")),
            "Pay Easy BV", Optional.empty());
    }

    /**
     * Writes consent 4001 the way a producer compiled against version 0 does: a 27-byte block, accounts without a
     * currency, and no redirectUri. Returns the number of bytes written.
     */
    public static int writeVersion0(MutableDirectBuffer buffer, int offset) {
        ConsentEncoder encoder = new ConsentEncoder()
            .wrapAndApplyHeader(buffer, offset, new MessageHeaderEncoder())
            .consentId(4001L)
            .customerId(1001L)
            .status(ConsentStatus.AUTHORISED)
            .expiresAtEpochMillis(EXPIRES.toEpochMilli())
            .channelCode((short) 7);
        encoder.permissions().clear().readAccounts(true).readTransactions(true);
        encoder.accountsCount(1).next().iban("NL91ABNA0417164300");
        encoder.tppName("Old Fintech BV");
        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }
}
