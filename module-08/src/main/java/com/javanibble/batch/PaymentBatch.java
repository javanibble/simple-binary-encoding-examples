package com.javanibble.batch;

import java.time.Instant;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;

/**
 * Many payments from one debtor account, sent as one message: the domain value behind Module 8.
 * <p>
 * Its shape – fixed fields, a group whose elements end in two var data fields, then var data – has many ways to
 * be written or read in the wrong order. With precedence checks generated, every one of them throws
 * (Module 8.1 and 8.2).
 *
 * @param batchId         unique id of the batch
 * @param debtorAccountId the account every payment is taken from
 * @param createdAt       when the batch was created, to the millisecond
 * @param payments        the payments, 1 to 1000, with unique ids; copied
 * @param reference       the debtor's own reference for the batch
 */
public record PaymentBatch(long batchId, long debtorAccountId, Instant createdAt, List<BatchPayment> payments,
                           String reference) {

    public static final int MAX_PAYMENTS = 1_000;

    public PaymentBatch {
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(reference, "reference");
        payments = List.copyOf(Objects.requireNonNull(payments, "payments"));
        if (payments.isEmpty() || payments.size() > MAX_PAYMENTS) {
            throw new IllegalArgumentException("a batch needs 1 to 1000 payments, got " + payments.size());
        }
        Set<Long> ids = new HashSet<>();
        for (BatchPayment payment : payments) {
            if (!ids.add(payment.paymentId())) {
                throw new IllegalArgumentException("duplicate paymentId " + payment.paymentId());
            }
        }
        createdAt = Instant.ofEpochMilli(createdAt.toEpochMilli());
    }

    public long totalCents() {
        return payments.stream().mapToLong(BatchPayment::amountCents).sum();
    }
}
