package com.javanibble.transfers;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

/**
 * A credit transfer from a debtor to a creditor: the domain value behind the Module 3 message.
 * <p>
 * Its components use the Java types a banking system would choose ({@link BigDecimal}, {@link Instant},
 * {@link LocalDate}, enums and sets). None of them exists on the wire, so each one shows a different SBE
 * convention: money as a composite with a fixed exponent (Module 3.1), a rate as a decimal with a floating
 * exponent, time as nanoseconds and a date as days (Module 3.2), enums (Module 3.3), a bit set (Module 3.4) and
 * nested composites (Module 3.5).
 *
 * @param transferId    unique id of the transfer
 * @param amount        the amount, positive, with at most two decimals
 * @param currency      ISO 4217 code of the amount; must be one the schema knows
 * @param fxRate        the exchange rate applied, positive; 1 when no conversion took place
 * @param scheme        the payment scheme
 * @param options       facts about the transfer; copied into an unmodifiable set
 * @param createdAt     when the transfer was created, to the nanosecond
 * @param executionDate the day the money should move
 * @param debtor        who pays
 * @param creditor      who is paid
 */
public record CreditTransfer(
    long transferId,
    BigDecimal amount,
    String currency,
    BigDecimal fxRate,
    PaymentScheme scheme,
    Set<TransferOption> options,
    Instant createdAt,
    LocalDate executionDate,
    Party debtor,
    Party creditor) {

    public CreditTransfer {
        Objects.requireNonNull(amount, "amount");
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(fxRate, "fxRate");
        Objects.requireNonNull(scheme, "scheme");
        Objects.requireNonNull(options, "options");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(executionDate, "executionDate");
        Objects.requireNonNull(debtor, "debtor");
        Objects.requireNonNull(creditor, "creditor");
        if (amount.signum() <= 0) {
            throw new IllegalArgumentException("amount must be positive: " + amount);
        }
        if (fxRate.signum() <= 0) {
            throw new IllegalArgumentException("fxRate must be positive: " + fxRate);
        }
        if (debtor.iban().equals(creditor.iban())) {
            throw new IllegalArgumentException("debtor and creditor must be different accounts: " + debtor.iban());
        }
        options = options.isEmpty() ? Set.of() : Set.copyOf(EnumSet.copyOf(options));
    }

    public boolean has(TransferOption option) {
        return options.contains(option);
    }
}
