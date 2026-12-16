package com.javanibble.module_03.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_03.support.SampleTransfers;
import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.TransferCodec;
import com.javanibble.transfers.WireFormats;
import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.DecimalEncoder;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MetaAttribute;
import com.javanibble.transfers.sbe.UTCTimestampNanosDecoder;

/**
 * Module 3.2 lab – decimals, timestamps and dates: conventions, not built-in types.
 * <ul>
 *   <li>A decimal is a mantissa and a power-of-ten exponent. Fix the exponent as a constant (Money) to save a byte,
 *       or send it (Decimal) when the precision varies.</li>
 *   <li>A timestamp is an integer count since an epoch; the unit is a constant inside the composite.</li>
 *   <li>{@code epoch} and {@code timeUnit} on a field are metadata only.</li>
 *   <li>Every conversion must be exact: the encoder writes whatever long or int it is given.</li>
 * </ul>
 * Never send money as float or double; SBE gives you the mantissa/exponent pattern for a reason.
 */
class DecimalsAndTimestampsTest {

    private final UnsafeBuffer buffer = SampleTransfers.newBuffer();
    private final TransferCodec codec = new TransferCodec();

    private CreditTransferDecoder decoded(CreditTransfer transfer) {
        codec.encode(transfer, buffer, 0);
        return new CreditTransferDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void aFixedExponentSendsOnlyTheMantissa() {
        CreditTransferDecoder decoder = decoded(SampleTransfers.sepaInstant()); // €1250.50

        assertThat(decoder.amount().mantissa()).isEqualTo(125_050L);
        assertThat(decoder.amount().exponent()).isEqualTo((byte) -2);
        assertThat(WireFormats.fromMinorUnits(125_050L, (byte) -2)).isEqualTo(new BigDecimal("1250.50"));
    }

    @Test
    void aFloatingExponentTravelsWithTheValue() {
        CreditTransferDecoder decoder = decoded(SampleTransfers.swiftInUsd()); // rate 1.0825

        assertThat(decoder.fxRate().mantissa()).isEqualTo(10_825L);
        assertThat(decoder.fxRate().exponent()).isEqualTo((byte) -4);
        assertThat(DecimalEncoder.ENCODED_LENGTH).isEqualTo(9); // 8 + 1: the exponent costs one byte
    }

    @Test
    void lostCentsAreRefused() {
        // 0.125 has three decimals; Money has room for two. Rounding would change the amount, so it throws.
        assertThatThrownBy(() -> WireFormats.toMinorUnits(new BigDecimal("0.125")))
            .isInstanceOf(ArithmeticException.class)
            .hasMessage("Rounding necessary");
        assertThat(WireFormats.toMinorUnits(new BigDecimal("7.5"))).isEqualTo(750L); // padding is fine
    }

    @Test
    void timestampsKeepTheirNanoseconds() {
        CreditTransferDecoder decoder = decoded(SampleTransfers.sepaInstant());
        UTCTimestampNanosDecoder createdAt = decoder.createdAt();

        assertThat(createdAt.unit()).isEqualTo((short) 9); // 10^-9 seconds, a constant
        assertThat(WireFormats.fromEpochNanos(createdAt.time())).isEqualTo(SampleTransfers.CREATED_AT);
        assertThat(createdAt.time() % 1_000_000_000L).isEqualTo(123_456_789L);
    }

    @Test
    void epochAndTimeUnitAreMetadata() {
        assertThat(CreditTransferDecoder.createdAtMetaAttribute(MetaAttribute.EPOCH)).isEqualTo("unix");
        assertThat(CreditTransferDecoder.createdAtMetaAttribute(MetaAttribute.TIME_UNIT)).isEqualTo("nanosecond");
    }

    @Test
    void nanosecondsRunOutIn2262() {
        assertThatThrownBy(() -> WireFormats.toEpochNanos(Instant.parse("2262-04-12T00:00:00Z")))
            .isInstanceOf(ArithmeticException.class);
    }

    @Test
    void aDateIsADayCount() {
        CreditTransferDecoder decoder = decoded(SampleTransfers.sepaInstant()); // executes 2026-01-15

        assertThat(decoder.executionDate()).isEqualTo((int) LocalDate.of(2026, 1, 15).toEpochDay()).isEqualTo(20_468);
        assertThat(CreditTransferDecoder.executionDateEncodingLength()).isEqualTo(2);
        assertThat(WireFormats.MAX_DATE).isEqualTo(LocalDate.of(2149, 6, 5)); // uint16 runs out here
    }
}
