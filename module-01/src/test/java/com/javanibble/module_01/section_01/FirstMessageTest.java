package com.javanibble.module_01.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.accounts.AccountBalance;
import com.javanibble.accounts.BalanceCodec;
import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.AccountBalanceEncoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.accounts.sbe.MessageHeaderEncoder;
import com.javanibble.module_01.support.Buffers;

/**
 * Module 1.1 lab – encoding and decoding your first SBE message.
 * <ul>
 *   <li>SbeTool turns the XML schema into an encoder and a decoder per message (see target/generated-sources/sbe).</li>
 *   <li>An encoder writes straight into a buffer; a decoder reads straight from one. There is no object in between.</li>
 *   <li>Setters return the encoder, so a whole message is one chain of calls.</li>
 * </ul>
 * Read the generated AccountBalanceEncoder once: it is plain Java, and every method is a few lines long.
 */
class FirstMessageTest {

    private final UnsafeBuffer buffer = Buffers.newBuffer();

    @Test
    void encodeThenDecode() {
        new AccountBalanceEncoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .accountId(1001L)
            .balanceCents(25_000L)
            .overdraftLimitCents(10_000L)
            .asOfEpochMillis(Buffers.AS_OF.toEpochMilli());

        AccountBalanceDecoder decoder = new AccountBalanceDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.accountId()).isEqualTo(1001L);
        assertThat(decoder.balanceCents()).isEqualTo(25_000L);
        assertThat(decoder.overdraftLimitCents()).isEqualTo(10_000L);
        assertThat(decoder.asOfEpochMillis()).isEqualTo(Buffers.AS_OF.toEpochMilli());
    }

    @Test
    void fieldsCanBeReadInAnyOrder() {
        new AccountBalanceEncoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .accountId(1001L)
            .asOfEpochMillis(0L) // fixed-size fields can also be written in any order
            .balanceCents(-500L);

        AccountBalanceDecoder decoder = new AccountBalanceDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        // Each fixed field sits at a known offset, so reading one never depends on reading another (Module 1.4).
        assertThat(decoder.balanceCents()).isEqualTo(-500L);
        assertThat(decoder.accountId()).isEqualTo(1001L);
        assertThat(decoder.overdraftLimitCents()).isZero(); // never written: a new byte[] is all zeros
    }

    @Test
    void theDomainCodecRoundTrips() {
        BalanceCodec codec = new BalanceCodec();
        AccountBalance balance = Buffers.sampleBalance();

        int written = codec.encode(balance, buffer, 0);
        AccountBalance decoded = codec.decode(buffer, 0);

        assertThat(written).isEqualTo(40).isEqualTo(BalanceCodec.ENCODED_LENGTH);
        assertThat(decoded).isEqualTo(balance); // records compare by value
        assertThat(decoded.availableCents()).isEqualTo(35_000L);
    }

    @Test
    void aNegativeBalanceSurvivesTheTrip() {
        BalanceCodec codec = new BalanceCodec();
        AccountBalance overdrawn = new AccountBalance(1002L, -7_550L, 10_000L, Buffers.AS_OF);

        codec.encode(overdrawn, buffer, 0);

        assertThat(codec.decode(buffer, 0).isOverdrawn()).isTrue();
        assertThat(codec.decode(buffer, 0).balanceCents()).isEqualTo(-7_550L); // int64 is signed
    }

    @Test
    void theGeneratedCodecsKnowTheirSchema() {
        // Static constants come straight from the XML: id, version and the size of the fixed block.
        assertThat(AccountBalanceEncoder.SCHEMA_ID).isEqualTo(101);
        assertThat(AccountBalanceEncoder.SCHEMA_VERSION).isZero();
        assertThat(AccountBalanceEncoder.TEMPLATE_ID).isEqualTo(1);
        assertThat(AccountBalanceEncoder.BLOCK_LENGTH).isEqualTo(32); // 4 fields x 8 bytes
    }
}
