package com.javanibble.module_03.section_05;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_03.support.SampleTransfers;
import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.TransferCodec;
import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.CreditTransferEncoder;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MessageHeaderEncoder;
import com.javanibble.transfers.sbe.PartyDecoder;
import com.javanibble.transfers.sbe.PartyEncoder;
import com.javanibble.transfers.sbe.RouteDecoder;
import com.javanibble.transfers.sbe.RouteEncoder;

/**
 * Module 3.5 lab – {@code <ref>} reuses a type inside a composite.
 * <ul>
 *   <li>{@code <ref name="debtor" type="Party"/>} embeds a whole composite under a new name.</li>
 *   <li>Two refs to the same composite get two flyweights at two offsets.</li>
 *   <li>Getters chain through the nesting: {@code route().creditor().iban()}.</li>
 *   <li>A composite's {@code toString()} decodes it for logging.</li>
 * </ul>
 * Define a type once and ref it everywhere; changing Party changes every place it is used.
 */
class RefsAndNestedCompositesTest {

    private final UnsafeBuffer buffer = SampleTransfers.newBuffer();

    @Test
    void chainThroughTheNesting() {
        new TransferCodec().encode(SampleTransfers.sepaInstant(), buffer, 0);

        CreditTransferDecoder decoder = new CreditTransferDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.route().debtor().iban()).isEqualTo("NL91ABNA0417164300");
        assertThat(decoder.route().creditor().bic()).isEqualTo("COBADEFFXXX");
        assertThat(decoder.route().creditor().country()).isEqualTo("DE");
    }

    @Test
    void twoRefsTwoOffsets() {
        assertThat(PartyEncoder.ENCODED_LENGTH).isEqualTo(47);  // 34 + 11 + 2
        assertThat(RouteEncoder.ENCODED_LENGTH).isEqualTo(94);  // two parties
        assertThat(RouteEncoder.debtorEncodingOffset()).isZero();
        assertThat(RouteEncoder.creditorEncodingOffset()).isEqualTo(47);
    }

    @Test
    void theRefAddsNoBytesOfItsOwn() {
        // <ref name="iban" type="Iban"/> is the same 34 bytes as declaring the char array inline.
        assertThat(PartyEncoder.ibanEncodingLength()).isEqualTo(34);
        assertThat(PartyEncoder.ibanEncodingOffset()).isZero();
        assertThat(PartyEncoder.bicEncodingOffset()).isEqualTo(34);
    }

    @Test
    void eachRefHasItsOwnFlyweight() {
        RouteEncoder route = new CreditTransferEncoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .route();

        PartyEncoder debtor = route.debtor();
        PartyEncoder creditor = route.creditor();

        assertThat(debtor).isNotSameAs(creditor);
        assertThat(creditor.offset() - debtor.offset()).isEqualTo(47);
    }

    @Test
    void aBlockMadeOfComposites() {
        // transferId 8 + Money 8 + currency 1 + Decimal 9 + scheme 1 + flags 1 + timestamp 8 + date 2 + Route 94
        assertThat(CreditTransferEncoder.BLOCK_LENGTH).isEqualTo(132);
        assertThat(CreditTransferEncoder.routeEncodingOffset()).isEqualTo(38);
    }

    @Test
    void compositesPrintThemselves() {
        new TransferCodec().encode(SampleTransfers.sepaInstant(), buffer, 0);

        PartyDecoder creditor = new CreditTransferDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder())
            .route()
            .creditor();

        assertThat(creditor).hasToString("(iban=DE89370400440532013000|bic=COBADEFFXXX|country=DE)");
    }

    @Test
    void theDomainCodecUsesOneHelperForBothParties() {
        TransferCodec codec = new TransferCodec();
        codec.encode(SampleTransfers.swiftInUsd(), buffer, 0); // Max pays Jane

        CreditTransfer decoded = codec.decode(buffer, 0);
        RouteDecoder route = new CreditTransferDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder()).route();

        assertThat(decoded.debtor()).isEqualTo(SampleTransfers.MAX);
        assertThat(decoded.creditor()).isEqualTo(SampleTransfers.JANE);
        assertThat(route.creditor().iban()).isEqualTo(SampleTransfers.JANE.iban());
    }
}
