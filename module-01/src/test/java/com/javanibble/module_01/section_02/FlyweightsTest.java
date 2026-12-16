package com.javanibble.module_01.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.accounts.BalanceCodec;
import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.AccountBalanceEncoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.accounts.sbe.MessageHeaderEncoder;
import com.javanibble.module_01.support.Buffers;

/**
 * Module 1.2 lab – codecs are flyweights over Agrona buffers.
 * <ul>
 *   <li>A flyweight holds no data, only a buffer reference and an offset; {@code wrap} points it somewhere else.</li>
 *   <li>A decoder reads the buffer on every call, so it sees later changes to the bytes (zero copy).</li>
 *   <li>{@code UnsafeBuffer} wraps a byte[], a heap or a direct ByteBuffer; {@code ExpandableArrayBuffer} grows.</li>
 * </ul>
 * Keep one encoder and one decoder per thread and re-wrap them; creating codecs per message defeats the design.
 */
class FlyweightsTest {

    private final UnsafeBuffer buffer = Buffers.newBuffer();
    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final AccountBalanceEncoder encoder = new AccountBalanceEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final AccountBalanceDecoder decoder = new AccountBalanceDecoder();

    @Test
    void oneDecoderReadsManyMessages() {
        encoder.wrapAndApplyHeader(buffer, 0, headerEncoder).accountId(1L);
        encoder.wrapAndApplyHeader(buffer, 40, headerEncoder).accountId(2L); // the same encoder, re-wrapped

        decoder.wrapAndApplyHeader(buffer, 0, headerDecoder);
        long first = decoder.accountId();
        decoder.wrapAndApplyHeader(buffer, 40, headerDecoder);
        long second = decoder.accountId();

        assertThat(first).isEqualTo(1L);
        assertThat(second).isEqualTo(2L);
        assertThat(decoder.offset()).isEqualTo(48); // 40 + the 8-byte header
    }

    @Test
    void aDecoderSeesLaterWritesToTheBuffer() {
        encoder.wrapAndApplyHeader(buffer, 0, headerEncoder).balanceCents(100L);
        decoder.wrapAndApplyHeader(buffer, 0, headerDecoder);
        assertThat(decoder.balanceCents()).isEqualTo(100L);

        encoder.balanceCents(999L); // write again, after the decoder was wrapped

        // Nothing was copied out at wrap time: the getter reads the bytes now.
        assertThat(decoder.balanceCents()).isEqualTo(999L);
    }

    @Test
    void unsafeBufferSharesTheArrayItWraps() {
        byte[] bytes = new byte[64];
        UnsafeBuffer view = new UnsafeBuffer(bytes);

        encoder.wrapAndApplyHeader(view, 0, headerEncoder).accountId(0x0102L);

        // The encoder wrote into our own array, little-endian: the lowest byte comes first.
        int accountIdOffset = MessageHeaderEncoder.ENCODED_LENGTH + AccountBalanceEncoder.accountIdEncodingOffset();
        assertThat(bytes[accountIdOffset]).isEqualTo((byte) 0x02);
        assertThat(bytes[accountIdOffset + 1]).isEqualTo((byte) 0x01);
        assertThat(view.byteArray()).isSameAs(bytes);
    }

    @Test
    void aDirectByteBufferWorksTheSameWay() {
        UnsafeBuffer offHeap = new UnsafeBuffer(ByteBuffer.allocateDirect(64)); // memory outside the Java heap
        BalanceCodec codec = new BalanceCodec();

        codec.encode(Buffers.sampleBalance(), offHeap, 0);

        assertThat(codec.decode(offHeap, 0)).isEqualTo(Buffers.sampleBalance());
        assertThat(offHeap.byteArray()).isNull(); // no array behind it; Module 11.2 goes further
    }

    @Test
    void expandableArrayBufferGrowsOnDemand() {
        ExpandableArrayBuffer growing = new ExpandableArrayBuffer(8);
        BalanceCodec codec = new BalanceCodec();

        int written = codec.encode(Buffers.sampleBalance(), growing, 100);

        assertThat(written).isEqualTo(40);
        assertThat(growing.capacity()).isGreaterThanOrEqualTo(140);
        assertThat(codec.decode(growing, 100)).isEqualTo(Buffers.sampleBalance());
    }

    @Test
    void aFixedBufferRefusesToOverflow() {
        UnsafeBuffer tooSmall = new UnsafeBuffer(new byte[16]);

        // The header fits (8 bytes), the body does not. Agrona's bounds check stops the write.
        assertThatThrownBy(() -> new BalanceCodec().encode(Buffers.sampleBalance(), tooSmall, 0))
            .isInstanceOf(IndexOutOfBoundsException.class)
            .hasMessage("Range [16, 16 + 8) out of bounds for length 16");
    }
}
