package com.javanibble.module_11.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;
import java.nio.ByteOrder;

import org.agrona.ExpandableDirectByteBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.ledger.PostingCodec;
import com.javanibble.module_11.support.SamplePostings;

/**
 * Module 11.2 lab – the buffers SBE writes into: heap, direct (off-heap), slices and expandable buffers.
 * <ul>
 *   <li>An {@code UnsafeBuffer} can wrap a {@code byte[]} or a direct {@code ByteBuffer}; the codecs cannot tell.</li>
 *   <li>Writes through the {@code UnsafeBuffer} land in the {@code ByteBuffer}'s memory but never move its position
 *       or limit.</li>
 *   <li>An {@code UnsafeBuffer} over part of another buffer lets a codec write at offset 0 of a slice.</li>
 *   <li>A fixed buffer that is too small throws; an expandable one grows (and allocates).</li>
 * </ul>
 * Direct buffers suit I/O: the OS reads and writes them without an extra copy through the heap.
 */
class OffHeapBuffersTest {

    private final PostingCodec codec = new PostingCodec();

    @Test
    void theSameCodecWorksOnHeapAndOffHeapMemory() {
        UnsafeBuffer heap = new UnsafeBuffer(new byte[64]);
        UnsafeBuffer direct = new UnsafeBuffer(ByteBuffer.allocateDirect(64));

        codec.encode(SamplePostings.salary(), heap, 0);
        codec.encode(SamplePostings.salary(), direct, 0);

        assertThat(heap.byteArray()).isNotNull();
        assertThat(direct.byteArray()).isNull();  // off-heap: there is no array behind it
        assertThat(direct.byteBuffer().isDirect()).isTrue();
        assertThat(codec.decode(direct, 0)).isEqualTo(codec.decode(heap, 0));
    }

    @Test
    void writesLandInTheByteBufferButNeverMoveItsPosition() {
        ByteBuffer nio = ByteBuffer.allocateDirect(64);
        UnsafeBuffer buffer = new UnsafeBuffer(nio);

        int length = codec.encode(SamplePostings.salary(), buffer, 0);

        assertThat(nio.getLong(8)).isEqualTo(1L);  // the same memory: postingId, read the JDK way
        assertThat(nio.position()).isZero();
        assertThat(nio.limit()).isEqualTo(64);     // set the limit to `length` before a channel write
        assertThat(length).isEqualTo(41);
    }

    @Test
    void aSliceLetsACodecWriteIntoTheMiddleOfABuffer() {
        UnsafeBuffer whole = new UnsafeBuffer(ByteBuffer.allocateDirect(128));
        UnsafeBuffer second = new UnsafeBuffer(whole, PostingCodec.ENCODED_LENGTH, PostingCodec.ENCODED_LENGTH);

        codec.encode(SamplePostings.salary(), whole, 0);
        codec.encode(SamplePostings.rent(), second, 0);

        assertThat(codec.decode(whole, PostingCodec.ENCODED_LENGTH)).isEqualTo(SamplePostings.rent());
        assertThat(second.capacity()).isEqualTo(41);
    }

    @Test
    void aFixedBufferThatIsTooSmallThrows() {
        UnsafeBuffer small = new UnsafeBuffer(new byte[16]);

        assertThatThrownBy(() -> codec.encode(SamplePostings.salary(), small, 0))
                .isInstanceOf(IndexOutOfBoundsException.class)
                .hasMessage("Range [16, 16 + 8) out of bounds for length 16");  // writing accountId, the second field
    }

    @Test
    void anExpandableBufferGrowsToFit() {
        ExpandableDirectByteBuffer expandable = new ExpandableDirectByteBuffer(16);

        codec.encode(SamplePostings.salary(), expandable, 0);

        assertThat(expandable.capacity()).isGreaterThanOrEqualTo(PostingCodec.ENCODED_LENGTH);
        assertThat(codec.decode(expandable, 0)).isEqualTo(SamplePostings.salary());
    }

    @Test
    void theByteBufferOrderDoesNotAffectTheCodecs() {
        ByteBuffer littleEndian = ByteBuffer.allocateDirect(64).order(ByteOrder.LITTLE_ENDIAN);
        UnsafeBuffer buffer = new UnsafeBuffer(littleEndian);

        codec.encode(SamplePostings.salary(), buffer, 0);

        // the generated code passes BIG_ENDIAN on every call, whatever the ByteBuffer says
        assertThat(codec.decode(buffer, 0)).isEqualTo(SamplePostings.salary());
        assertThat(littleEndian.getLong(8)).isEqualTo(Long.reverseBytes(1L));
    }
}
