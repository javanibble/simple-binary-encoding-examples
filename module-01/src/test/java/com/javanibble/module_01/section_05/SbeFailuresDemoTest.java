package com.javanibble.module_01.section_05;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import com.javanibble.accounts.AccountBalance;
import com.javanibble.accounts.BalanceCodec;
import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.accounts.sbe.MessageHeaderEncoder;
import com.javanibble.module_01.support.Buffers;

/**
 * Module 1.5 – every test here FAILS on purpose. Read each failure message.
 * <pre>mvn test -pl module-01 -Dtest=SbeFailuresDemoTest -DexcludedGroups=none</pre>
 * <ul>
 *   <li>Three failures come from SBE or Agrona themselves; learn to recognise them.</li>
 *   <li>One is an assertion failure, because SBE itself noticed nothing wrong.</li>
 * </ul>
 * The quiet failure is the dangerous one: SBE trusts the offset and the schema you give it.
 */
@Tag("expected-failure-tests")
class SbeFailuresDemoTest {

    private final UnsafeBuffer buffer = Buffers.newBuffer();
    private final BalanceCodec codec = new BalanceCodec();

    @Test
    void bufferTooSmall() {
        UnsafeBuffer tooSmall = new UnsafeBuffer(new byte[16]);

        // java.lang.IndexOutOfBoundsException: Range [16, 16 + 8) out of bounds for length 16
        codec.encode(Buffers.sampleBalance(), tooSmall, 0);
    }

    @Test
    void wrongTemplateId() {
        new MessageHeaderEncoder().wrap(buffer, 0).templateId(7).schemaId(101).blockLength(32).version(0);

        // java.lang.IllegalStateException: Invalid TEMPLATE_ID: 7
        new AccountBalanceDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void foreignSchema() {
        codec.encode(Buffers.sampleBalance(), buffer, 0);
        new MessageHeaderEncoder().wrap(buffer, 0).schemaId(202);

        // com.javanibble.accounts.UnexpectedMessageException:
        //   Expected AccountBalance (schemaId=101, templateId=1) but found schemaId=202, templateId=1
        codec.decode(buffer, 0);
    }

    @Test
    void decodedFromTheWrongOffset() {
        codec.encode(Buffers.sampleBalance(), buffer, 0);

        // No exception: the decoder reads whatever is at offset 1. Only the assertion catches it.
        // org.opentest4j.AssertionFailedError: expected: 1001L but was: 256256L
        AccountBalance decoded = codec.decode(shiftedByOne(buffer), 0);
        assertThat(decoded.accountId()).isEqualTo(1001L);
    }

    /** A view of the same bytes, one byte later; the header no longer lines up. */
    private static UnsafeBuffer shiftedByOne(UnsafeBuffer source) {
        UnsafeBuffer view = new UnsafeBuffer(new byte[source.capacity()]);
        view.putBytes(1, source, 0, source.capacity() - 1);
        view.putBytes(0, source, 0, 8); // keep a valid header so the codec accepts it
        return view;
    }
}
