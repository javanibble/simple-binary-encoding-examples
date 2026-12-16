package com.javanibble.module_01.section_04;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteOrder;
import java.nio.charset.StandardCharsets;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.accounts.BalanceCodec;
import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.AccountBalanceEncoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.module_01.support.Buffers;

/**
 * Module 1.4 lab – where every byte of a message goes.
 * <ul>
 *   <li>Fields are laid out in schema order at fixed offsets; the codecs expose them as static methods.</li>
 *   <li>The schema says {@code byteOrder="littleEndian"}, so multi-byte numbers start with the lowest byte.</li>
 *   <li>Nothing on the wire names a field or marks where one ends: the schema IS the documentation.</li>
 * </ul>
 * A hex dump plus the generated offsets is all you need to debug an SBE message.
 */
class WireLayoutTest {

    private final UnsafeBuffer buffer = Buffers.newBuffer();

    @Test
    void fieldsSitAtFixedOffsets() {
        assertThat(AccountBalanceEncoder.accountIdEncodingOffset()).isZero();
        assertThat(AccountBalanceEncoder.balanceCentsEncodingOffset()).isEqualTo(8);
        assertThat(AccountBalanceEncoder.overdraftLimitCentsEncodingOffset()).isEqualTo(16);
        assertThat(AccountBalanceEncoder.asOfEpochMillisEncodingOffset()).isEqualTo(24);
        assertThat(AccountBalanceEncoder.asOfEpochMillisEncodingLength()).isEqualTo(8);
    }

    @Test
    void theHeaderInHex() {
        new BalanceCodec().encode(Buffers.sampleBalance(), buffer, 0);

        // blockLength=32 (0x20), templateId=1, schemaId=101 (0x65), version=0 – each a little-endian uint16.
        assertThat(Buffers.hex(buffer, 0, 8)).isEqualTo("20 00 01 00 65 00 00 00");
    }

    @Test
    void aFieldCanBeReadWithoutTheDecoder() {
        new BalanceCodec().encode(Buffers.sampleBalance(), buffer, 0);

        int body = MessageHeaderDecoder.ENCODED_LENGTH;
        long balance = buffer.getLong(body + AccountBalanceDecoder.balanceCentsEncodingOffset(), ByteOrder.LITTLE_ENDIAN);

        assertThat(balance).isEqualTo(25_000L); // this is all the generated getter does
        assertThat(Buffers.hex(buffer, body + 8, 8)).isEqualTo("a8 61 00 00 00 00 00 00"); // 25000 = 0x61a8
    }

    @Test
    void theWrongByteOrderReadsNonsense() {
        new BalanceCodec().encode(Buffers.sampleBalance(), buffer, 0);

        long misread = buffer.getLong(8 + 8, ByteOrder.BIG_ENDIAN);

        assertThat(misread).isEqualTo(0xa861_0000_0000_0000L).isNotEqualTo(25_000L); // Module 11.1 uses bigEndian
    }

    @Test
    void theWrongOffsetIsNotDetected() {
        new BalanceCodec().encode(Buffers.sampleBalance(), buffer, 0);

        // Forgetting the header: the decoder wraps 8 bytes too early and happily returns other fields' bytes.
        AccountBalanceDecoder decoder = new AccountBalanceDecoder()
            .wrap(buffer, 0, AccountBalanceDecoder.BLOCK_LENGTH, 0);

        assertThat(decoder.accountId()).isNotEqualTo(1001L);
        assertThat(decoder.balanceCents()).isEqualTo(1001L); // the real accountId
    }

    @Test
    void binaryIsSmallerThanText() {
        String json = """
            {"accountId":1001,"balanceCents":25000,"overdraftLimitCents":10000,"asOfEpochMillis":1768469400000}""";

        int sbe = new BalanceCodec().encode(Buffers.sampleBalance(), buffer, 0);

        assertThat(sbe).isEqualTo(40);
        assertThat(json.getBytes(StandardCharsets.UTF_8)).hasSize(99); // and it must be parsed, not just read
    }
}
