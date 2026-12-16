package com.javanibble.module_02.section_02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.OptionalInt;
import java.util.OptionalLong;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_02.support.SampleAuthorisations;
import com.javanibble.payments.AuthorisationCodec;
import com.javanibble.payments.CardAuthorisation;
import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MessageHeaderEncoder;
import com.javanibble.payments.sbe.MetaAttribute;

/**
 * Module 2.2 lab – optional fields are "null values", not missing bytes.
 * <ul>
 *   <li>{@code presence="optional"} keeps the field in the block; one value of its range means "not set".</li>
 *   <li>The default null values are the extremes: Long.MIN_VALUE for int64, 255 for uint8, NaN for float.</li>
 *   <li>A type can pick its own: {@code nullValue="0"} on Attempt makes 0 mean "not sent".</li>
 *   <li>Getters return the raw value; turning it into an Optional is your code's job.</li>
 * </ul>
 * Always compare against the generated {@code xxxNullValue()} method, never a hard-coded number.
 */
class OptionalFieldsTest {

    private final UnsafeBuffer buffer = SampleAuthorisations.newBuffer();
    private final AuthorisationCodec codec = new AuthorisationCodec();

    @Test
    void theDefaultNullValues() {
        assertThat(CardAuthorisationEncoder.cashbackMinorNullValue()).isEqualTo(Long.MIN_VALUE); // optional int64
        assertThat(CardAuthorisationEncoder.merchantCategoryNullValue()).isEqualTo(65_535);     // uint16
        assertThat(CardAuthorisationEncoder.riskScoreNullValue()).isNaN();                       // float
        assertThat(CardAuthorisationEncoder.merchantNameNullValue()).isEqualTo((byte) 0);       // char
    }

    @Test
    void aCustomNullValue() {
        // <type name="Attempt" primitiveType="uint8" presence="optional" nullValue="0"/>
        assertThat(CardAuthorisationEncoder.attemptNullValue()).isEqualTo((short) 0);
        assertThat(CardAuthorisationEncoder.attemptMinValue()).isEqualTo((short) 0); // min/max are not adjusted
    }

    @Test
    void aMissingValueTravelsAsTheNullValue() {
        codec.encode(SampleAuthorisations.groceriesWithCashback(), buffer, 0); // attempt is empty

        CardAuthorisationDecoder decoder =
            new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.attempt()).isEqualTo(CardAuthorisationDecoder.attemptNullValue());
        assertThat(decoder.cashbackMinor()).isEqualTo(2_000L);
    }

    @Test
    void theCodecTurnsNullValuesIntoEmptyOptionals() {
        codec.encode(SampleAuthorisations.coffee(), buffer, 0); // no cashback

        CardAuthorisation decoded = codec.decode(buffer, 0);

        assertThat(decoded.cashbackMinor()).isEqualTo(OptionalLong.empty());
        assertThat(decoded.attempt()).isEqualTo(OptionalInt.of(1));
        assertThat(decoded).isEqualTo(SampleAuthorisations.coffee());
    }

    @Test
    void anUnwrittenOptionalIsNotNull() {
        new CardAuthorisationEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .amountMinor(450L); // cashbackMinor never set

        CardAuthorisationDecoder decoder =
            new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        // The buffer was zeroed, so the field reads as 0 – a real value, not the null value. Always set optionals.
        assertThat(decoder.cashbackMinor()).isZero().isNotEqualTo(CardAuthorisationDecoder.cashbackMinorNullValue());
    }

    @Test
    void nothingStopsANullValueInARequiredField() {
        new CardAuthorisationEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .riskScore(Float.NaN); // riskScore is required, but its null value is still a float

        CardAuthorisationDecoder decoder =
            new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.riskScore()).isNaN();
        assertThat(CardAuthorisationDecoder.riskScoreMetaAttribute(MetaAttribute.PRESENCE)).isEqualTo("required");
    }
}
