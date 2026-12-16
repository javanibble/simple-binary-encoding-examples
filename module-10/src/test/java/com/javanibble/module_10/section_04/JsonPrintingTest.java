package com.javanibble.module_10.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.ByteBuffer;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.json.JsonPrinter;

import com.javanibble.gateway.JsonView;
import com.javanibble.gateway.SchemaLoader;
import com.javanibble.gateway.UnknownMessageException;
import com.javanibble.module_10.support.SamplePayments;

/**
 * Module 10.4 lab – {@code JsonPrinter}: any SBE message as JSON, driven by the IR.
 * <ul>
 *   <li>It is an OTF decoder with a JSON-writing {@code TokenListener}, so it needs no generated code.</li>
 *   <li>Enums print their name, sets print every choice, constants print their value from the IR.</li>
 *   <li>Var data with a {@code characterEncoding} prints as text; without one it prints as hex.</li>
 *   <li>It checks the schema id but not the template id.</li>
 * </ul>
 * Use it for logs and debugging; the output is readable JSON, not a contract to parse.
 */
class JsonPrintingTest {

    private final Ir ir = SchemaLoader.gatewayIr();
    private final JsonView view = new JsonView(ir);
    private final UnsafeBuffer buffer = SamplePayments.newBuffer();

    @Test
    void aFlatMessagePrintsAsIndentedJson() {
        SamplePayments.writeSettled(buffer, 0);

        String json = view.toJson(buffer, 0);

        assertThat(json).isEqualTo("""
                {
                    "paymentId": 7001,
                    "settledAtEpochMillis": 1768469400000
                }""");
    }

    @Test
    void enumsAndCharArraysPrintAsText() {
        SamplePayments.writeRequested(buffer, 0);

        String json = view.toJson(buffer, 0);

        assertThat(json)
                .contains("\"currency\": \"EUR\"")
                .contains("\"merchant\": \"ACME01\"");
    }

    @Test
    void setsPrintEveryChoiceAndConstantsPrintTheirValue() {
        SamplePayments.writeRequested(buffer, 0);

        String json = view.toJson(buffer, 0);

        assertThat(json)
                .contains("\"risk\": { \"newDevice\": true, \"highValue\": false, \"crossBorder\": true }")
                .contains("\"exponent\": -2");
    }

    @Test
    void groupsPrintAsArraysAndVarDataAsTextOrHex() {
        SamplePayments.writeRequested(buffer, 0);

        String json = view.toJson(buffer, 0);

        assertThat(json)
                .contains("\"splits\": [")
                .contains("\"accountId\": 5002")
                .contains("\"reference\": \"INV-2026-001\"")
                .contains("\"signature\": \"cafebabe\"");
    }

    @Test
    void theByteBufferFormReadsFromIndexZero() {
        int length = SamplePayments.writeSettled(buffer, 0);
        byte[] bytes = new byte[length];
        buffer.getBytes(0, bytes);

        String json = new JsonPrinter(ir).print(ByteBuffer.wrap(bytes));

        assertThat(json).isEqualTo(view.toJson(buffer, 0));
    }

    @Test
    void jsonPrinterChecksTheSchemaId() {
        SamplePayments.writeSettled(buffer, 0);
        buffer.putShort(4, (short) 99);  // schema id

        assertThatThrownBy(() -> new JsonPrinter(ir).print(new StringBuilder(), buffer, 0))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Required schema id 110 but was 99");
    }

    @Test
    void butNotTheTemplateIdSoTheViewChecksItFirst() {
        SamplePayments.writeSettled(buffer, 0);
        buffer.putShort(2, (short) 9);  // template id

        assertThatThrownBy(() -> new JsonPrinter(ir).print(new StringBuilder(), buffer, 0))
                .isInstanceOf(NullPointerException.class)
                .hasMessageContaining("\"msgTokens\" is null");
        assertThatThrownBy(() -> view.toJson(buffer, 0))
                .isInstanceOf(UnknownMessageException.class)
                .hasMessage("Unknown message: schemaId=110, templateId=9");
    }
}
