package com.javanibble.module_10.section_03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.otf.OtfHeaderDecoder;

import com.javanibble.gateway.InspectedMessage;
import com.javanibble.gateway.MessageInspector;
import com.javanibble.gateway.SchemaLoader;
import com.javanibble.gateway.UnknownMessageException;
import com.javanibble.gateway.sbe.MessageHeaderDecoder;
import com.javanibble.gateway.sbe.PaymentRequestedDecoder;
import com.javanibble.module_10.support.SamplePayments;

/**
 * Module 10.3 lab – on-the-fly (OTF) decoding: reading any message with the IR instead of generated code.
 * <ul>
 *   <li>{@code OtfHeaderDecoder} reads the header using the header's own tokens.</li>
 *   <li>{@code OtfMessageDecoder.decode} walks the message's tokens and calls a {@code TokenListener}.</li>
 *   <li>The callbacks arrive in wire order: block fields, groups, then var data.</li>
 *   <li>The OTF decoder trusts the buffer: an unknown enum value is just a number to it.</li>
 * </ul>
 * OTF is slower than generated code, so use it for tools – gateways, loggers, replays – not the hot path.
 */
class OnTheFlyDecodingTest {

    private final Ir ir = SchemaLoader.gatewayIr();
    private final MessageInspector inspector = new MessageInspector(ir);
    private final UnsafeBuffer buffer = SamplePayments.newBuffer();

    @Test
    void theHeaderDecoderNeedsOnlyTheIr() {
        SamplePayments.writeRequested(buffer, 0);
        OtfHeaderDecoder header = new OtfHeaderDecoder(ir.headerStructure());

        assertThat(header.encodedLength()).isEqualTo(8);
        assertThat(header.getTemplateId(buffer, 0)).isEqualTo(1);
        assertThat(header.getSchemaId(buffer, 0)).isEqualTo(110);
        assertThat(header.getBlockLength(buffer, 0)).isEqualTo(24);
        assertThat(header.getSchemaVersion(buffer, 0)).isZero();
    }

    @Test
    void everyValueIsVisitedInWireOrder() {
        SamplePayments.writeRequested(buffer, 0);

        InspectedMessage message = inspector.inspect(buffer, 0);

        assertThat(message.name()).isEqualTo("PaymentRequested");
        assertThat(message.fields().keySet()).containsExactly(
                "paymentId", "amount.mantissa", "amount.exponent", "currency", "merchant", "risk",
                "splits[]", "splits[0].accountId", "splits[0].basisPoints",
                "splits[1].accountId", "splits[1].basisPoints",
                "reference", "signature");
    }

    @Test
    void compositesEnumsAndSetsBecomeText() {
        SamplePayments.writeRequested(buffer, 0);

        InspectedMessage message = inspector.inspect(buffer, 0);

        assertThat(message.field("amount.mantissa")).isEqualTo("1999");
        assertThat(message.field("amount.exponent")).isEqualTo("-2");  // from the IR: constants are not on the wire
        assertThat(message.field("currency")).isEqualTo("EUR");
        assertThat(message.field("merchant")).isEqualTo("ACME01");
        assertThat(message.field("risk")).isEqualTo("[newDevice, crossBorder]");
    }

    @Test
    void groupsAndVarDataFollowTheBlock() {
        SamplePayments.writeRequested(buffer, 0);

        InspectedMessage message = inspector.inspect(buffer, 0);

        assertThat(message.field("splits[]")).isEqualTo("2");
        assertThat(message.field("splits[1].accountId")).isEqualTo("5002");
        assertThat(message.field("splits[1].basisPoints")).isEqualTo("3000");
        assertThat(message.field("reference")).isEqualTo(SamplePayments.REFERENCE);
        assertThat(message.field("signature")).isEqualTo("cafebabe");  // no characterEncoding, so hex
    }

    @Test
    void theDecoderReadsExactlyWhatTheEncoderWrote() {
        int written = SamplePayments.writeRequested(buffer, 0);

        InspectedMessage message = inspector.inspect(buffer, 0);

        assertThat(message.encodedLength()).isEqualTo(written).isEqualTo(76);
    }

    @Test
    void oneInspectorReadsEveryMessageOfTheSchema() {
        int first = SamplePayments.writeRequested(buffer, 0);
        SamplePayments.writeSettled(buffer, first);

        InspectedMessage settled = inspector.inspect(buffer, first);

        assertThat(settled.name()).isEqualTo("PaymentSettled");
        assertThat(settled.templateId()).isEqualTo(2);
        assertThat(settled.field("settledAtEpochMillis")).isEqualTo(Long.toString(SamplePayments.SETTLED_AT));
    }

    @Test
    void anUnknownEnumValueIsShownNotThrown() {
        SamplePayments.writeRequested(buffer, 0);
        buffer.putByte(8 + 16, (byte) 9);  // header + the currency offset from the IR
        PaymentRequestedDecoder generated = new PaymentRequestedDecoder()
                .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(inspector.inspect(buffer, 0).field("currency")).isEqualTo("UNKNOWN(9)");
        assertThatThrownBy(generated::currency)
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Unknown value: 9");
    }

    @Test
    void aTemplateTheIrDoesNotKnowIsRejected() {
        SamplePayments.writeRequested(buffer, 0);
        buffer.putShort(2, (short) 9);  // template id

        assertThatThrownBy(() -> inspector.inspect(buffer, 0))
                .isInstanceOf(UnknownMessageException.class)
                .hasMessage("Unknown message: schemaId=110, templateId=9");
    }
}
