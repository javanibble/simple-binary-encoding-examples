package com.javanibble.module_10.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.ByteOrder;
import java.util.ArrayList;
import java.util.List;

import org.junit.jupiter.api.Test;
import uk.co.real_logic.sbe.PrimitiveType;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.ir.Signal;
import uk.co.real_logic.sbe.ir.Token;

import com.javanibble.gateway.SchemaLoader;
import com.javanibble.gateway.sbe.PaymentRequestedEncoder;
import com.javanibble.module_10.support.TokenLookup;

/**
 * Module 10.1 lab – the intermediate representation (IR) that every SBE generator and decoder starts from.
 * <ul>
 *   <li>{@code XmlSchemaParser} checks the XML; {@code IrGenerator} flattens it into an {@code Ir}.</li>
 *   <li>Each message is one flat list of tokens: BEGIN/END pairs around fields, composites, enums, sets, groups
 *       and var data, with ENCODING tokens for the primitives.</li>
 *   <li>Tokens carry what a decoder needs: schema id, offset, encoded length and how many tokens to skip.</li>
 * </ul>
 * Rule of thumb: if generated code can do it, the IR knows how – generated code is just the IR written out as Java.
 */
class IntermediateRepresentationTest {

    private final Ir ir = SchemaLoader.gatewayIr();
    private final List<Token> requested = ir.getMessage(1);

    @Test
    void theIrCarriesTheSchemaIdentity() {
        assertThat(ir.id()).isEqualTo(110);
        assertThat(ir.version()).isZero();
        assertThat(ir.semanticVersion()).isEqualTo("1.0");
        assertThat(ir.packageName()).isEqualTo("com.javanibble.gateway.sbe");
        assertThat(ir.byteOrder()).isEqualTo(ByteOrder.LITTLE_ENDIAN);
        assertThat(ir.description()).isEqualTo("Payments seen by the API gateway");
    }

    @Test
    void aMessageIsOneFlatListOfTokens() {
        Token begin = requested.getFirst();
        Token end = requested.getLast();

        assertThat(begin.signal()).isEqualTo(Signal.BEGIN_MESSAGE);
        assertThat(begin.name()).isEqualTo("PaymentRequested");
        assertThat(end.signal()).isEqualTo(Signal.END_MESSAGE);
        // the BEGIN token knows how many tokens the whole message spans
        assertThat(begin.componentTokenCount()).isEqualTo(requested.size()).isEqualTo(52);
    }

    @Test
    void theBeginMessageTokenHoldsTheBlockLength() {
        Token begin = requested.getFirst();

        assertThat(begin.encodedLength())
                .isEqualTo(PaymentRequestedEncoder.BLOCK_LENGTH)
                .isEqualTo(24);
    }

    @Test
    void fieldTokensCarryTheSchemaIdAndTheOffset() {
        int index = TokenLookup.indexOf(requested, Signal.BEGIN_FIELD, "currency");
        Token field = requested.get(index);
        Token type = requested.get(index + 1);

        assertThat(field.id()).isEqualTo(3);
        assertThat(field.offset()).isEqualTo(16);
        assertThat(field.encodedLength()).isEqualTo(1);
        // the token after BEGIN_FIELD describes the field's type
        assertThat(type.signal()).isEqualTo(Signal.BEGIN_ENUM);
        assertThat(type.name()).isEqualTo("Currency");
        assertThat(type.encoding().primitiveType()).isEqualTo(PrimitiveType.UINT8);
    }

    @Test
    void componentTokenCountJumpsOverAWholeField() {
        List<String> blockFields = new ArrayList<>();

        int i = 1;  // skip BEGIN_MESSAGE
        while (requested.get(i).signal() == Signal.BEGIN_FIELD) {
            blockFields.add(requested.get(i).name());
            i += requested.get(i).componentTokenCount();
        }

        assertThat(blockFields).containsExactly("paymentId", "amount", "currency", "merchant", "risk");
        // after the block come the groups, then the var data
        assertThat(requested.get(i).signal()).isEqualTo(Signal.BEGIN_GROUP);
    }

    @Test
    void constantsCostNoBytesButKeepTheirValue() {
        Token exponent = TokenLookup.first(requested, Signal.ENCODING, "exponent");

        assertThat(exponent.isConstantEncoding()).isTrue();
        assertThat(exponent.encodedLength()).isZero();
        assertThat(exponent.encoding().constValue().longValue()).isEqualTo(-2);
    }

    @Test
    void variableLengthDataHasNoFixedLength() {
        Token reference = TokenLookup.first(requested, Signal.BEGIN_VAR_DATA, "reference");
        Token bytes = TokenLookup.first(requested, Signal.ENCODING, "varData");

        assertThat(reference.id()).isEqualTo(20);
        assertThat(bytes.encodedLength()).isEqualTo(Token.VARIABLE_LENGTH);
        assertThat(bytes.encoding().characterEncoding()).isEqualTo("UTF-8");
    }

    @Test
    void theHeaderIsDescribedSeparately() {
        var header = ir.headerStructure();

        assertThat(header.tokens().getFirst().name()).isEqualTo("messageHeader");
        assertThat(header.tokens().getFirst().encodedLength()).isEqualTo(8);
        assertThat(header.templateIdType()).isEqualTo(PrimitiveType.UINT16);
    }

    @Test
    void namedTypesAreListedOnTheirOwnToo() {
        List<Token> currency = ir.getType("Currency");

        assertThat(currency.getFirst().signal()).isEqualTo(Signal.BEGIN_ENUM);
        assertThat(currency).filteredOn(token -> token.signal() == Signal.VALID_VALUE)
                .extracting(Token::name)
                .containsExactly("EUR", "GBP", "USD");
        assertThat(ir.types()).extracting(tokens -> tokens.getFirst().name())
                .contains("Money", "Currency", "RiskFlags", "messageHeader");
    }
}
