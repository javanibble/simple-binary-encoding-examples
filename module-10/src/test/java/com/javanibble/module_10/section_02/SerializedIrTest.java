package com.javanibble.module_10.section_02;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.ir.Token;

import com.javanibble.gateway.IrFiles;
import com.javanibble.gateway.MessageInspector;
import com.javanibble.gateway.SchemaException;
import com.javanibble.gateway.SchemaLoader;
import com.javanibble.module_10.support.SamplePayments;

/**
 * Module 10.2 lab – serialized IR: the schema as a compact SBE-encoded file instead of XML.
 * <ul>
 *   <li>SbeTool writes it with {@code -Dsbe.generate.ir=true}; this module's POM does so during the build.</li>
 *   <li>{@code IrEncoder} and {@code IrDecoder} write and read it from a file or a {@code ByteBuffer}.</li>
 *   <li>Every token survives the round trip; the schema's description does not.</li>
 * </ul>
 * Ship serialized IR with tools that must read any message: they start faster and need no XML parser.
 */
class SerializedIrTest {

    private final Ir fromXml = SchemaLoader.gatewayIr();

    @Test
    void theBuildPutSerializedIrOnTheClasspath() {
        Ir fromBuild = IrFiles.fromClasspath(SchemaLoader.GATEWAY_IR);

        assertThat(fromBuild.id()).isEqualTo(110);
        assertThat(new MessageInspector(fromBuild).messageNames())
                .containsExactly("PaymentRequested", "PaymentSettled");
    }

    @Test
    void aRoundTripThroughAFileKeepsEveryToken(@TempDir Path dir) throws IOException {
        Path file = dir.resolve("payment-gateway.sbeir");

        int written = IrFiles.write(fromXml, file);
        Ir read = IrFiles.read(file);

        assertThat(Files.size(file)).isEqualTo(written);
        assertThat(describe(read.getMessage(1))).isEqualTo(describe(fromXml.getMessage(1)));
        assertThat(describe(read.getMessage(2))).isEqualTo(describe(fromXml.getMessage(2)));
    }

    @Test
    void aRoundTripThroughABufferNeedsNoFile() {
        ByteBuffer buffer = IrFiles.toBuffer(fromXml);

        Ir read = IrFiles.fromBuffer(buffer);

        assertThat(buffer.limit()).isPositive();
        assertThat(read.getMessage(1)).hasSameSizeAs(fromXml.getMessage(1));
        assertThat(read.types()).hasSameSizeAs(fromXml.types());
    }

    @Test
    void theSchemaDescriptionIsNotSerialized() {
        Ir read = IrFiles.fromBuffer(IrFiles.toBuffer(fromXml));

        assertThat(fromXml.description()).isEqualTo("Payments seen by the API gateway");
        assertThat(read.description()).isNull();
        // message descriptions live in tokens, so those do survive
        assertThat(read.getMessage(1).getFirst().description()).isEqualTo("A client asked the gateway to move money");
    }

    @Test
    void serializedIrDecodesExactlyLikeTheXml() {
        var buffer = SamplePayments.newBuffer();
        SamplePayments.writeRequested(buffer, 0);
        Ir fromBuild = IrFiles.fromClasspath(SchemaLoader.GATEWAY_IR);

        var viaXml = new MessageInspector(fromXml).inspect(buffer, 0);
        var viaIr = new MessageInspector(fromBuild).inspect(buffer, 0);

        assertThat(viaIr).isEqualTo(viaXml);
    }

    @Test
    void aFileThatIsNotIrIsRejected(@TempDir Path dir) throws IOException {
        Path junk = Files.write(dir.resolve("junk.sbeir"), new byte[] {1, 2, 3, 4, 5, 6, 7, 8, 9, 10});

        // the IR frame starts with the IR schema's own version, so junk fails on the first check
        assertThatThrownBy(() -> IrFiles.read(junk))
                .isInstanceOf(SchemaException.class)
                .hasMessage("Invalid IR file: junk.sbeir")
                .hasRootCauseMessage("Unknown SBE version: 134678021");
    }

    private static List<String> describe(List<Token> tokens) {
        return tokens.stream()
                .map(token -> token.signal() + " " + token.name() + " id=" + token.id()
                        + " offset=" + token.offset() + " length=" + token.encodedLength())
                .toList();
    }
}
