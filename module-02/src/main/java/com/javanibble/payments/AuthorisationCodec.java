package com.javanibble.payments;

import java.util.Objects;
import java.util.OptionalInt;
import java.util.OptionalLong;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MessageHeaderEncoder;

/**
 * Converts {@link CardAuthorisation} values to and from SBE messages.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>Optional values map to the schema's null values and back, so {@code OptionalLong.empty()} becomes
 *       {@code Long.MIN_VALUE} on the wire and {@code OptionalInt.empty()} becomes 0 (Module 2.2).</li>
 *   <li>It narrows Java types to the wire types by hand: {@code int} to {@code short} for a uint8 and to
 *       {@code byte} for an int8 (Module 2.1).</li>
 *   <li>It enforces the schema's {@code minValue}/{@code maxValue}, read from the generated codec, before writing
 *       anything, and throws {@link FieldOutOfRangeException} (Module 2.5).</li>
 * </ul>
 * One instance re-uses its flyweights, so it must not be shared between threads.
 */
public final class AuthorisationCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final CardAuthorisationEncoder encoder = new CardAuthorisationEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final CardAuthorisationDecoder decoder = new CardAuthorisationDecoder();

    /** Writes the header and the authorisation at {@code offset}; returns the number of bytes written. */
    public int encode(CardAuthorisation authorisation, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(authorisation, "authorisation");
        Objects.requireNonNull(buffer, "buffer");
        requireInRange("amountMinor", authorisation.amountMinor(),
            CardAuthorisationEncoder.amountMinorMinValue(), CardAuthorisationEncoder.amountMinorMaxValue());
        requireInRange("merchantCategory", authorisation.merchantCategory(),
            CardAuthorisationEncoder.merchantCategoryMinValue(), CardAuthorisationEncoder.merchantCategoryMaxValue());

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .authorisationId(authorisation.authorisationId())
            .amountMinor(authorisation.amountMinor())
            .currency(authorisation.currency())
            .merchantCategory(authorisation.merchantCategory())
            .terminalId(authorisation.terminalId())
            .attempt(authorisation.attempt().isPresent()
                ? (short) authorisation.attempt().getAsInt()
                : CardAuthorisationEncoder.attemptNullValue())
            .utcOffsetHours((byte) authorisation.utcOffsetHours())
            .riskScore(authorisation.riskScore())
            .cashbackMinor(authorisation.cashbackMinor().orElse(CardAuthorisationEncoder.cashbackMinorNullValue()))
            .maskedPan(authorisation.maskedPan())
            .merchantName(authorisation.merchantName());

        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** Reads the authorisation at {@code offset}, turning null values back into empty optionals. */
    public CardAuthorisation decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        short attempt = decoder.attempt();
        long cashback = decoder.cashbackMinor();
        return new CardAuthorisation(
            decoder.authorisationId(),
            decoder.amountMinor(),
            decoder.currency(),
            decoder.merchantCategory(),
            decoder.terminalId(),
            attempt == CardAuthorisationDecoder.attemptNullValue() ? OptionalInt.empty() : OptionalInt.of(attempt),
            decoder.utcOffsetHours(),
            decoder.riskScore(),
            cashback == CardAuthorisationDecoder.cashbackMinorNullValue() ? OptionalLong.empty() : OptionalLong.of(cashback),
            decoder.maskedPan(),
            decoder.merchantName());
    }

    private static void requireInRange(String field, long value, long min, long max) {
        if (value < min || value > max) {
            throw new FieldOutOfRangeException(field, value, min, max);
        }
    }
}
