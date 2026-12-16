package com.javanibble.module_02.support;

import java.util.OptionalInt;
import java.util.OptionalLong;

import org.agrona.concurrent.UnsafeBuffer;

import com.javanibble.payments.CardAuthorisation;

/**
 * Sample authorisations and buffers for the Module 2 tests.
 */
public final class SampleAuthorisations {

    private SampleAuthorisations() {
    }

    /** A 256-byte heap buffer; one CardAuthorisation message takes 88. */
    public static UnsafeBuffer newBuffer() {
        return new UnsafeBuffer(new byte[256]);
    }

    /** €4.50 at a coffee bar: first attempt, no cashback. */
    public static CardAuthorisation coffee() {
        return new CardAuthorisation(
            700_001L, 450L, "EUR", 5814, 42L, OptionalInt.of(1), 1, 0.05f, OptionalLong.empty(),
            "492181******1234", "Cafe Nibble Amsterdam");
    }

    /** £60.00 at a supermarket with £20.00 cashback; the terminal doesn't send an attempt number. */
    public static CardAuthorisation groceriesWithCashback() {
        return new CardAuthorisation(
            700_002L, 6_000L, "GBP", 5411, 4_000_000_000L, OptionalInt.empty(), 0, 0.12f, OptionalLong.of(2_000L),
            "535522******9876", "Fresh Market Leeds");
    }

    /** The coffee authorisation with another amount. */
    public static CardAuthorisation coffeeFor(long amountMinor) {
        CardAuthorisation c = coffee();
        return new CardAuthorisation(
            c.authorisationId(), amountMinor, c.currency(), c.merchantCategory(), c.terminalId(), c.attempt(),
            c.utcOffsetHours(), c.riskScore(), c.cashbackMinor(), c.maskedPan(), c.merchantName());
    }
}
