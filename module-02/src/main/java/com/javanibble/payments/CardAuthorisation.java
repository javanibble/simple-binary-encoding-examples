package com.javanibble.payments;

import java.util.Objects;
import java.util.OptionalInt;
import java.util.OptionalLong;
import java.util.regex.Pattern;

/**
 * A request to approve a card payment: the domain value behind the Module 2 message.
 * <p>
 * Its components were picked to need almost every SBE primitive type (Module 2.1). Two of them are optional,
 * which the wire can only express with a reserved "null value" (Module 2.2), and three are short texts that fit
 * fixed-length character arrays (Module 2.4). Format rules live here; ranges that the schema declares are checked
 * by {@link AuthorisationCodec}, because SBE itself never checks them (Module 2.5).
 *
 * @param authorisationId  unique id of the request, sent as uint64
 * @param amountMinor      the amount in cents
 * @param currency         ISO 4217 code such as {@code EUR}
 * @param merchantCategory ISO 18245 merchant category code such as 5814 (fast food)
 * @param terminalId       the card terminal, an unsigned 32-bit number (0 to 4294967295)
 * @param attempt          which retry this is, starting at 1; empty when the terminal doesn't say
 * @param utcOffsetHours   the terminal's offset from UTC, -12 to 14
 * @param riskScore        the acquirer's fraud score, 0.0 to 1.0
 * @param cashbackMinor    cash handed out with the purchase, in cents; empty when none was asked for
 * @param maskedPan        the card number with its middle digits masked, e.g. {@code 492181******1234}
 * @param merchantName     the name printed on the statement
 */
public record CardAuthorisation(
    long authorisationId,
    long amountMinor,
    String currency,
    int merchantCategory,
    long terminalId,
    OptionalInt attempt,
    int utcOffsetHours,
    float riskScore,
    OptionalLong cashbackMinor,
    String maskedPan,
    String merchantName) {

    private static final Pattern CURRENCY = Pattern.compile("[A-Z]{3}");
    private static final Pattern MASKED_PAN = Pattern.compile("\\d{6}\\*{2,9}\\d{4}");

    public CardAuthorisation {
        Objects.requireNonNull(currency, "currency");
        Objects.requireNonNull(attempt, "attempt");
        Objects.requireNonNull(cashbackMinor, "cashbackMinor");
        Objects.requireNonNull(maskedPan, "maskedPan");
        Objects.requireNonNull(merchantName, "merchantName");
        if (!CURRENCY.matcher(currency).matches()) {
            throw new IllegalArgumentException("currency must be three upper-case letters: " + currency);
        }
        if (!MASKED_PAN.matcher(maskedPan).matches()) {
            throw new IllegalArgumentException("maskedPan must look like 492181******1234: " + maskedPan);
        }
        if (merchantName.isBlank()) {
            throw new IllegalArgumentException("merchantName must not be blank");
        }
        if (terminalId < 0 || terminalId > 0xFFFF_FFFFL) {
            throw new IllegalArgumentException("terminalId must fit in an unsigned 32-bit number: " + terminalId);
        }
        if (attempt.isPresent() && (attempt.getAsInt() < 1 || attempt.getAsInt() > 254)) {
            throw new IllegalArgumentException("attempt must be 1 to 254: " + attempt.getAsInt());
        }
        if (utcOffsetHours < -12 || utcOffsetHours > 14) {
            throw new IllegalArgumentException("utcOffsetHours must be -12 to 14: " + utcOffsetHours);
        }
        if (!(riskScore >= 0.0f && riskScore <= 1.0f)) { // also rejects NaN
            throw new IllegalArgumentException("riskScore must be 0.0 to 1.0: " + riskScore);
        }
    }

    /** The total taken from the card: the purchase plus any cashback. */
    public long totalMinor() {
        return amountMinor + cashbackMinor.orElse(0L);
    }
}
