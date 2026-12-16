package com.javanibble.module_11.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.ledger.PostingCodec;
import com.javanibble.ledger.sbe.LedgerPostingEncoder;
import com.javanibble.ledger.sbe.MessageHeaderEncoder;
import com.javanibble.module_11.support.SamplePostings;

/**
 * Module 11.1 lab – byte order: the schema's {@code byteOrder} decides how every multi-byte number is laid out.
 * <ul>
 *   <li>{@code byteOrder="bigEndian"} puts the most significant byte first (network byte order).</li>
 *   <li>It applies to the whole schema, the message header included.</li>
 *   <li>Generated codecs always pass the order explicitly; Agrona's one-argument getters use the CPU's order.</li>
 *   <li>A JDK {@code ByteBuffer} is big-endian by default; an Agrona buffer is native (little-endian on x86 and ARM).</li>
 * </ul>
 * Prefer little-endian unless a peer requires network order: on today's CPUs it needs no byte swapping.
 */
class ByteOrderTest {

    private static final int HEADER = MessageHeaderEncoder.ENCODED_LENGTH;
    private static final int AMOUNT_OFFSET = HEADER + LedgerPostingEncoder.amountCentsEncodingOffset();

    private final PostingCodec codec = new PostingCodec();
    private final UnsafeBuffer buffer = new UnsafeBuffer(new byte[64]);

    @Test
    void theSchemaDecidesTheByteOrderOfEveryCodec() {
        assertThat(LedgerPostingEncoder.BYTE_ORDER).isEqualTo(ByteOrder.BIG_ENDIAN);
        assertThat(MessageHeaderEncoder.BYTE_ORDER).isEqualTo(ByteOrder.BIG_ENDIAN);
    }

    @Test
    void bigEndianPutsTheMostSignificantByteFirst() {
        codec.encode(SamplePostings.salary(), buffer, 0);

        // postingId 1 is the first field of the body
        assertThat(SamplePostings.hex(buffer, HEADER, 8)).isEqualTo("00 00 00 00 00 00 00 01");
    }

    @Test
    void theHeaderFollowsTheSchemaByteOrderToo() {
        codec.encode(SamplePostings.salary(), buffer, 0);

        // blockLength 33, templateId 1, schemaId 111, version 0 – each high byte first
        assertThat(SamplePostings.hex(buffer, 0, HEADER)).isEqualTo("00 21 00 01 00 6f 00 00");
    }

    @Test
    void readingInTheWrongOrderGivesTheBytesReversed() {
        codec.encode(SamplePostings.salary(), buffer, 0);

        long rightOrder = buffer.getLong(AMOUNT_OFFSET, ByteOrder.BIG_ENDIAN);
        long nativeOrder = buffer.getLong(AMOUNT_OFFSET);  // no order: the CPU's own

        assertThat(rightOrder).isEqualTo(250_000L);
        assertThat(ByteOrder.nativeOrder()).isEqualTo(ByteOrder.LITTLE_ENDIAN);  // true on x86-64 and ARM64
        assertThat(nativeOrder).isEqualTo(Long.reverseBytes(250_000L));
    }

    @Test
    void aJdkByteBufferIsBigEndianUntilToldOtherwise() {
        codec.encode(SamplePostings.salary(), buffer, 0);
        ByteBuffer jdk = ByteBuffer.wrap(buffer.byteArray());

        assertThat(jdk.order()).isEqualTo(ByteOrder.BIG_ENDIAN);
        assertThat(jdk.getLong(AMOUNT_OFFSET)).isEqualTo(250_000L);
        assertThat(jdk.order(ByteOrder.LITTLE_ENDIAN).getLong(AMOUNT_OFFSET)).isEqualTo(Long.reverseBytes(250_000L));
    }

    @Test
    void singleBytesHaveNoByteOrder() {
        codec.encode(SamplePostings.salary(), buffer, 0);

        // the char enum is one byte, so it reads the same either way
        assertThat((char) buffer.getByte(HEADER + LedgerPostingEncoder.sideEncodingOffset())).isEqualTo('C');
    }

    @Test
    void theCodecsSwapBackSoARoundTripIsExact() {
        codec.encode(SamplePostings.salary(), buffer, 0);

        assertThat(codec.decode(buffer, 0)).isEqualTo(SamplePostings.salary());
    }
}
