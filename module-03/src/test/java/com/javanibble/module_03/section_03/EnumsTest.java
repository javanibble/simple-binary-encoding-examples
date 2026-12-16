package com.javanibble.module_03.section_03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_03.support.SampleTransfers;
import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.TransferCodec;
import com.javanibble.transfers.sbe.Channel;
import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.CreditTransferEncoder;
import com.javanibble.transfers.sbe.CurrencyCode;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MessageHeaderEncoder;
import com.javanibble.transfers.sbe.Scheme;

/**
 * Module 3.3 lab – enums map names to small numbers or characters.
 * <ul>
 *   <li>{@code encodingType="uint8"} stores a number; {@code encodingType="char"} stores one ASCII character.</li>
 *   <li>Every generated enum gets a NULL_VAL for the encoding's null value.</li>
 *   <li>An unknown value on the wire throws from the getter; {@code xxxRaw()} reads it without throwing.</li>
 *   <li>A constant field can point at an enum value with {@code valueRef}.</li>
 * </ul>
 * Map generated enums to domain enums at the edge, as TransferCodec does.
 */
class EnumsTest {

    private final UnsafeBuffer buffer = SampleTransfers.newBuffer();
    private final int body = MessageHeaderEncoder.ENCODED_LENGTH;

    private CreditTransferDecoder decoder() {
        return new CreditTransferDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void aNumericEnumStoresItsNumber() {
        new TransferCodec().encode(SampleTransfers.swiftInUsd(), buffer, 0);

        assertThat(decoder().currency()).isEqualTo(CurrencyCode.USD);
        assertThat(buffer.getByte(body + CreditTransferEncoder.currencyEncodingOffset())).isEqualTo((byte) 3);
        assertThat(CurrencyCode.USD.value()).isEqualTo((short) 3);
    }

    @Test
    void aCharEnumStoresACharacter() {
        new TransferCodec().encode(SampleTransfers.sepaInstant(), buffer, 0);

        assertThat(decoder().scheme()).isEqualTo(Scheme.SEPA_INST);
        assertThat((char) buffer.getByte(body + CreditTransferEncoder.schemeEncodingOffset())).isEqualTo('I');
    }

    @Test
    void lookUpByValue() {
        assertThat(CurrencyCode.get((short) 2)).isEqualTo(CurrencyCode.GBP);
        assertThat(Scheme.get((byte) 'W')).isEqualTo(Scheme.SWIFT);
        assertThat(CurrencyCode.get((short) 255)).isEqualTo(CurrencyCode.NULL_VAL); // the uint8 null value
    }

    @Test
    void anUnknownValueThrowsFromTheGetter() {
        new TransferCodec().encode(SampleTransfers.sepaInstant(), buffer, 0);
        buffer.putByte(body + CreditTransferEncoder.currencyEncodingOffset(), (byte) 9); // a newer sender's currency?

        assertThatThrownBy(() -> decoder().currency())
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("Unknown value: 9");
        assertThat(decoder().currencyRaw()).isEqualTo((short) 9); // the raw getter never throws; Module 7.4 has more
    }

    @Test
    void anUnsetEnumReadsAsItsZeroValue() {
        new CreditTransferEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder()); // currency never set

        // A zeroed buffer holds 0, which is not a CurrencyCode at all – EUR is 1.
        assertThatThrownBy(() -> decoder().currency()).hasMessage("Unknown value: 0");
    }

    @Test
    void aConstantEnumField() {
        // <field name="channel" type="Channel" presence="constant" valueRef="Channel.ONLINE"/>
        CreditTransferDecoder overEmptyBuffer =
            new CreditTransferDecoder().wrap(buffer, 0, CreditTransferDecoder.BLOCK_LENGTH, 0);

        assertThat(overEmptyBuffer.channel()).isEqualTo(Channel.ONLINE); // read from the schema, not the buffer
        // Quirk: the length reports the enum's size (1), but the field sits at the end of the block and
        // BLOCK_LENGTH leaves it out. Nothing is written for it.
        assertThat(CreditTransferEncoder.channelEncodingLength()).isEqualTo(1);
        assertThat(CreditTransferEncoder.channelEncodingOffset()).isEqualTo(CreditTransferEncoder.BLOCK_LENGTH);
    }

    @Test
    void theDomainCodecRefusesAnUnknownCurrency() {
        CreditTransfer transfer = SampleTransfers.sepaInstant();
        CreditTransfer inJpy = new CreditTransfer(
            transfer.transferId(), transfer.amount(), "JPY", transfer.fxRate(), transfer.scheme(), transfer.options(),
            transfer.createdAt(), transfer.executionDate(), transfer.debtor(), transfer.creditor());

        assertThatThrownBy(() -> new TransferCodec().encode(inJpy, buffer, 0))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageContaining("No enum constant com.javanibble.transfers.sbe.CurrencyCode.JPY");
    }
}
