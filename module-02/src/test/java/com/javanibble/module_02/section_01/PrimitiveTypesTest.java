package com.javanibble.module_02.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_02.support.SampleAuthorisations;
import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MessageHeaderEncoder;

/**
 * Module 2.1 lab – SBE primitive types and the Java types that carry them.
 * <ul>
 *   <li>Signed types map one to one: int8 → byte, int16 → short, int32 → int, int64 → long.</li>
 *   <li>Unsigned types widen to the next Java type: uint8 → short, uint16 → int, uint32 → long.</li>
 *   <li>uint64 has no wider Java type, so it stays a long and big values look negative.</li>
 *   <li>The encoder does not range-check: an out-of-range value is silently truncated to the field's size.</li>
 * </ul>
 * Check the generated getter's return type before you assume what you will get back.
 */
class PrimitiveTypesTest {

    private final UnsafeBuffer buffer = SampleAuthorisations.newBuffer();
    private final CardAuthorisationEncoder encoder =
        new CardAuthorisationEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private CardAuthorisationDecoder decoder() {
        return new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void unsignedTypesWidenInJava() {
        encoder.attempt((short) 200)               // uint8  → short, 0 to 254 (255 is the null value)
            .merchantCategory(5814)                // uint16 → int
            .terminalId(4_000_000_000L);           // uint32 → long, more than Integer.MAX_VALUE

        assertThat(decoder().attempt()).isEqualTo((short) 200);
        assertThat(decoder().merchantCategory()).isEqualTo(5814);
        assertThat(decoder().terminalId()).isEqualTo(4_000_000_000L);
        assertThat(CardAuthorisationEncoder.terminalIdEncodingLength()).isEqualTo(4); // still 4 bytes on the wire
    }

    @Test
    void signedTypesKeepTheirJavaSize() {
        encoder.utcOffsetHours((byte) -5); // int8 → byte

        assertThat(decoder().utcOffsetHours()).isEqualTo((byte) -5);
        assertThat(CardAuthorisationEncoder.utcOffsetHoursMinValue()).isEqualTo((byte) -127); // -128 is the null value
    }

    @Test
    void uint64AboveLongMaxLooksNegative() {
        long id = Long.parseUnsignedLong("18000000000000000000"); // > Long.MAX_VALUE, valid for uint64

        encoder.authorisationId(id);

        assertThat(decoder().authorisationId()).isNegative(); // the bits are right, Java just reads them signed
        assertThat(Long.toUnsignedString(decoder().authorisationId())).isEqualTo("18000000000000000000");
    }

    @Test
    void outOfRangeValuesAreTruncatedSilently() {
        encoder.merchantCategory(70_000) // uint16 holds 0 to 65535
            .terminalId(-1L);            // uint32 cannot be negative

        // No exception: only the low 16 and 32 bits are written.
        assertThat(decoder().merchantCategory()).isEqualTo(70_000 - 65_536);
        assertThat(decoder().terminalId()).isEqualTo(4_294_967_295L);
    }

    @Test
    void floatsAreIeee754() {
        encoder.riskScore(0.1f);

        assertThat(decoder().riskScore()).isEqualTo(0.1f);
        assertThat((double) decoder().riskScore()).isNotEqualTo(0.1); // 0.1f is not exactly 0.1: never use float for money
        assertThat(CardAuthorisationEncoder.riskScoreEncodingLength()).isEqualTo(4);
    }

    @Test
    void sizesAddUpToTheBlockLength() {
        int sum = CardAuthorisationEncoder.authorisationIdEncodingLength()   // 8
            + CardAuthorisationEncoder.amountMinorEncodingLength()          // 8
            + CardAuthorisationEncoder.currencyEncodingLength()             // 3
            + CardAuthorisationEncoder.merchantCategoryEncodingLength()     // 2
            + CardAuthorisationEncoder.terminalIdEncodingLength()           // 4
            + CardAuthorisationEncoder.attemptEncodingLength()              // 1
            + CardAuthorisationEncoder.utcOffsetHoursEncodingLength()       // 1
            + CardAuthorisationEncoder.riskScoreEncodingLength()            // 4
            + CardAuthorisationEncoder.cashbackMinorEncodingLength()        // 8
            + CardAuthorisationEncoder.maskedPanEncodingLength()            // 19
            + CardAuthorisationEncoder.merchantNameEncodingLength();        // 22

        // No padding is added: fields are packed back to back, aligned or not.
        assertThat(sum).isEqualTo(CardAuthorisationEncoder.BLOCK_LENGTH).isEqualTo(80);
        assertThat(CardAuthorisationEncoder.terminalIdEncodingOffset()).isEqualTo(21); // not a multiple of 4
    }
}
