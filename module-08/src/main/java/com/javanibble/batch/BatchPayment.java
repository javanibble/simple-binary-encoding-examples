package com.javanibble.batch;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * One payment in a batch: an element of the {@code payments} group, with two var data fields of its own.
 *
 * @param paymentId    unique id within the batch
 * @param amountCents  the amount in cents, positive
 * @param creditorName who is paid; ASCII, 1 to 254 characters
 * @param remittance   the text the creditor sees, such as an invoice number; may be empty
 */
public record BatchPayment(long paymentId, long amountCents, String creditorName, String remittance) {

    public BatchPayment {
        Objects.requireNonNull(creditorName, "creditorName");
        Objects.requireNonNull(remittance, "remittance");
        if (amountCents <= 0) {
            throw new IllegalArgumentException("amountCents must be positive: " + amountCents);
        }
        if (creditorName.isEmpty() || creditorName.length() > 254
            || !StandardCharsets.US_ASCII.newEncoder().canEncode(creditorName)) {
            throw new IllegalArgumentException("creditorName must be 1 to 254 ASCII characters: " + creditorName);
        }
    }
}
