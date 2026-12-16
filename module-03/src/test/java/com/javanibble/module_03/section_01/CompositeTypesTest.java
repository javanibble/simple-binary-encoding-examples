package com.javanibble.module_03.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import java.math.BigDecimal;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_03.support.SampleTransfers;
import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.TransferCodec;
import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.CreditTransferEncoder;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MessageHeaderEncoder;
import com.javanibble.transfers.sbe.MoneyDecoder;
import com.javanibble.transfers.sbe.MoneyEncoder;

/**
 * Module 3.1 lab – composite types group fields that belong together.
 * <ul>
 *   <li>A {@code <composite>} gets its own encoder/decoder flyweight, reached through the message's getter.</li>
 *   <li>Composite setters return the composite, so a chain cannot go back to the message.</li>
 *   <li>A composite is inlined in the block: no header, no length, just its fields in order.</li>
 *   <li>The message header is a composite too – that's why it has MessageHeaderEncoder/Decoder.</li>
 * </ul>
 * Give a composite a domain name (Money, Party) so the schema reads like the business.
 */
class CompositeTypesTest {

    private final UnsafeBuffer buffer = SampleTransfers.newBuffer();

    @Test
    void writeAndReadAComposite() {
        CreditTransferEncoder encoder = new CreditTransferEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        encoder.amount().mantissa(125_050L); // amount() returns the MoneyEncoder flyweight

        MoneyDecoder amount = new CreditTransferDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder())
            .amount();

        assertThat(amount.mantissa()).isEqualTo(125_050L);
        assertThat(amount.exponent()).isEqualTo((byte) -2); // a constant inside the composite
    }

    @Test
    void compositeSettersReturnTheComposite() {
        CreditTransferEncoder encoder = new CreditTransferEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

        MoneyEncoder money = encoder.amount().mantissa(100L);

        // The chain is now on MoneyEncoder; keep the message encoder in a variable to continue.
        assertThat(money).isInstanceOf(MoneyEncoder.class);
        assertThat(encoder.transferId(1L)).isSameAs(encoder);
    }

    @Test
    void theCompositeFlyweightIsReused() {
        CreditTransferEncoder encoder = new CreditTransferEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

        // Each call returns the same MoneyEncoder, re-wrapped – no allocation per call.
        assertThat(encoder.amount()).isSameAs(encoder.amount());
    }

    @Test
    void aCompositeIsInlinedInTheBlock() {
        assertThat(MoneyEncoder.ENCODED_LENGTH).isEqualTo(8);        // the int64 mantissa; the exponent is constant
        assertThat(CreditTransferEncoder.amountEncodingOffset()).isEqualTo(8);
        assertThat(CreditTransferEncoder.currencyEncodingOffset()).isEqualTo(16); // right after the composite
    }

    @Test
    void theDomainCodecFillsEveryComposite() {
        TransferCodec codec = new TransferCodec();

        int written = codec.encode(SampleTransfers.sepaInstant(), buffer, 0);
        CreditTransfer decoded = codec.decode(buffer, 0);

        assertThat(written).isEqualTo(MessageHeaderEncoder.ENCODED_LENGTH + CreditTransferEncoder.BLOCK_LENGTH);
        assertThat(decoded).isEqualTo(SampleTransfers.sepaInstant());
        assertThat(decoded.amount()).isEqualTo(new BigDecimal("1250.50"));
    }

    @Test
    void theHeaderIsAComposite() {
        assertThat(MessageHeaderEncoder.ENCODED_LENGTH).isEqualTo(8);
        assertThat(MessageHeaderEncoder.blockLengthEncodingOffset()).isZero();
        assertThat(MessageHeaderEncoder.versionEncodingOffset()).isEqualTo(6);
    }
}
