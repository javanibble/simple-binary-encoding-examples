package com.javanibble.module_06.section_04;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.identity.EventFormatter;
import com.javanibble.identity.IdentityEventCodec;
import com.javanibble.identity.sbe.LoginSucceededDecoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.MessageHeaderEncoder;
import com.javanibble.identity.sbe.SessionEndedDecoder;
import com.javanibble.identity.sbe.SessionEndedEncoder;
import com.javanibble.module_06.support.SampleIdentityEvents;

/**
 * Module 6.4 lab – printing messages with the generated toString and appendTo.
 * <ul>
 *   <li>Every generated decoder prints the header facts, then every field, var data in quotes.</li>
 *   <li>{@code toString()} on an encoder decodes what it has written so far.</li>
 *   <li>{@code appendTo(StringBuilder)} writes into a builder you reuse; printing does not move the decoder.</li>
 *   <li>Composites print as (a=..|b=..) and sets as {a,b}.</li>
 * </ul>
 * Use these for logs and test failures; they allocate, so keep them off the hot path.
 */
class LoggingTest {

    private final ExpandableArrayBuffer buffer = SampleIdentityEvents.newBuffer();
    private final IdentityEventCodec codec = new IdentityEventCodec();

    @Test
    void aDecoderPrintsItself() {
        codec.encode(SampleIdentityEvents.login(), buffer, 0);

        LoginSucceededDecoder decoder = new LoginSucceededDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder).hasToString(
            "[LoginSucceeded](sbeTemplateId=1|sbeSchemaId=106|sbeSchemaVersion=0|sbeBlockLength=24):"
                + "userId=1001|sessionId=77|atEpochMillis=1768469405000|username='jane'");
    }

    @Test
    void printingDoesNotMoveTheDecoder() {
        codec.encode(SampleIdentityEvents.login(), buffer, 0);
        LoginSucceededDecoder decoder = new LoginSucceededDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        decoder.toString(); // reads the username var data internally...

        assertThat(decoder.username()).isEqualTo("jane"); // ...yet the decoder can still read it itself
    }

    @Test
    void anEncoderPrintsWhatItHasWritten() {
        SessionEndedEncoder encoder = new SessionEndedEncoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .sessionId(77L);

        assertThat(encoder.toString()).endsWith(":sessionId=77|atEpochMillis=0"); // the second field isn't set yet
    }

    @Test
    void setsAndEnumsPrintByName() {
        codec.encode(SampleIdentityEvents.token(), buffer, 0);
        String tokenLine = new EventFormatter().format(buffer, 0);
        codec.encode(SampleIdentityEvents.wrongPassword(), buffer, 0);
        String failedLine = new EventFormatter().format(buffer, 0);

        assertThat(tokenLine).contains("scopes={accountsRead,paymentsWrite}", "tokenId='tok-8f2c'");
        assertThat(failedLine).contains("reason=BAD_PASSWORD");
    }

    @Test
    void appendToReusesOneBuilder() {
        codec.encode(SampleIdentityEvents.logout(), buffer, 0);
        StringBuilder line = new StringBuilder("event: ");

        new SessionEndedDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder())
            .appendTo(line);

        assertThat(line).startsWith("event: [SessionEnded]").endsWith("sessionId=77|atEpochMillis=1768470000000");
    }

    @Test
    void theFormatterHandlesAnyMessage() {
        EventFormatter formatter = new EventFormatter();
        new MessageHeaderEncoder().wrap(buffer, 0).templateId(9).schemaId(106);
        String unknown = formatter.format(buffer, 0);
        new MessageHeaderEncoder().wrap(buffer, 0).templateId(1).schemaId(42);
        String foreign = formatter.format(buffer, 0);

        assertThat(unknown).isEqualTo("[unknown templateId=9]");
        assertThat(foreign).isEqualTo("[unknown schemaId=42 templateId=1]");
    }

    @Test
    void theHeaderPrintsToo() {
        codec.encode(SampleIdentityEvents.logout(), buffer, 0);

        assertThat(new MessageHeaderDecoder().wrap(buffer, 0))
            .hasToString("(blockLength=16|templateId=4|schemaId=106|version=0)");
    }
}
