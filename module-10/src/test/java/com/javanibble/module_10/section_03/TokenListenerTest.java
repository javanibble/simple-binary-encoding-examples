package com.javanibble.module_10.section_03;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.agrona.DirectBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.ir.Token;
import uk.co.real_logic.sbe.otf.AbstractTokenListener;
import uk.co.real_logic.sbe.otf.OtfHeaderDecoder;
import uk.co.real_logic.sbe.otf.OtfMessageDecoder;
import uk.co.real_logic.sbe.otf.Types;

import com.javanibble.gateway.SchemaLoader;
import com.javanibble.module_10.support.SamplePayments;

/**
 * Module 10.3 – writing your own {@code TokenListener}, as {@code FieldCollector} does for the gateway.
 * <ul>
 *   <li>{@code AbstractTokenListener} implements every callback as a no-op: override only what you need.</li>
 *   <li>{@code onEncoding} hands you the buffer, an index and the type's encoding; {@code Types} reads the value.</li>
 *   <li>Groups report a header, then a begin/end pair per element.</li>
 *   <li>{@code decode} returns the offset just after the message, so you can walk a stream of messages.</li>
 * </ul>
 * Tip: call {@code decode} with the header's block length and version, never the IR's, so newer messages decode.
 */
class TokenListenerTest {

    private static final int HEADER_LENGTH = 8;

    private final Ir ir = SchemaLoader.gatewayIr();
    private final UnsafeBuffer buffer = SamplePayments.newBuffer();

    @Test
    void overrideOnlyTheCallbacksYouNeed() {
        SamplePayments.writeRequested(buffer, 0);
        List<String> events = new ArrayList<>();

        decode(new AbstractTokenListener() {
            @Override
            public void onGroupHeader(Token token, int numInGroup) {
                events.add(token.name() + " x" + numInGroup);
            }

            @Override
            public void onBeginGroup(Token token, int groupIndex, int numInGroup) {
                events.add(token.name() + "[" + groupIndex + "]");
            }
        });

        assertThat(events).containsExactly("splits x2", "splits[0]", "splits[1]");
    }

    @Test
    void aListenerCanTotalAGroupWithoutGeneratedCode() {
        SamplePayments.writeRequested(buffer, 0);
        long[] total = {0};

        decode(new AbstractTokenListener() {
            @Override
            public void onEncoding(Token fieldToken, DirectBuffer buffer, int index, Token typeToken, int version) {
                if (fieldToken.name().equals("basisPoints")) {
                    total[0] += Types.getLong(buffer, index, typeToken.encoding());
                }
            }
        });

        assertThat(total[0]).isEqualTo(10_000);  // 7000 + 3000: the splits cover the whole amount
    }

    @Test
    void decodeReturnsTheOffsetAfterTheMessage() {
        int written = SamplePayments.writeRequested(buffer, 0);

        int end = decode(new AbstractTokenListener() {
        });

        assertThat(end).isEqualTo(written);
    }

    @Test
    void theFieldTokenNamesTheFieldAndTheTypeTokenNamesItsType() {
        SamplePayments.writeSettled(buffer, 0);
        List<String> seen = new ArrayList<>();

        decode(new AbstractTokenListener() {
            @Override
            public void onEncoding(Token fieldToken, DirectBuffer buffer, int index, Token typeToken, int version) {
                seen.add(fieldToken.name() + ":" + typeToken.name() + "@" + (index - HEADER_LENGTH));
            }
        });

        assertThat(seen).containsExactly("paymentId:uint64@0", "settledAtEpochMillis:int64@8");
    }

    private int decode(AbstractTokenListener listener) {
        OtfHeaderDecoder header = new OtfHeaderDecoder(ir.headerStructure());
        return OtfMessageDecoder.decode(
                buffer, HEADER_LENGTH, header.getSchemaVersion(buffer, 0), header.getBlockLength(buffer, 0),
                ir.getMessage(header.getTemplateId(buffer, 0)), listener);
    }
}
