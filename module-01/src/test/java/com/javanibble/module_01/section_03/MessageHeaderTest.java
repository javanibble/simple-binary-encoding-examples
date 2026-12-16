package com.javanibble.module_01.section_03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.accounts.BalanceCodec;
import com.javanibble.accounts.UnexpectedMessageException;
import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.AccountBalanceEncoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.accounts.sbe.MessageHeaderEncoder;
import com.javanibble.module_01.support.Buffers;

/**
 * Module 1.3 lab – the message header in front of every message.
 * <ul>
 *   <li>Four uint16 fields: blockLength, templateId, schemaId and version – 8 bytes in total.</li>
 *   <li>{@code wrapAndApplyHeader} on an encoder writes them; on a decoder it reads them and checks the template id.</li>
 *   <li>The decoder does NOT check the schema id: messages from two schemas can share template ids.</li>
 * </ul>
 * Read the header first when you don't know what a buffer holds (Module 6.2 builds a dispatcher on it).
 */
class MessageHeaderTest {

    private final UnsafeBuffer buffer = Buffers.newBuffer();

    @Test
    void theHeaderDescribesTheMessage() {
        new AccountBalanceEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);

        assertThat(header.blockLength()).isEqualTo(AccountBalanceEncoder.BLOCK_LENGTH);  // 32
        assertThat(header.templateId()).isEqualTo(AccountBalanceEncoder.TEMPLATE_ID);    // 1
        assertThat(header.schemaId()).isEqualTo(AccountBalanceEncoder.SCHEMA_ID);        // 101
        assertThat(header.version()).isEqualTo(AccountBalanceEncoder.SCHEMA_VERSION);    // 0
        assertThat(MessageHeaderDecoder.ENCODED_LENGTH).isEqualTo(8);
    }

    @Test
    void plainWrapWritesNoHeader() {
        AccountBalanceEncoder encoder = new AccountBalanceEncoder().wrap(buffer, 0); // body only, at offset 0
        encoder.accountId(1001L);

        // The first 8 bytes are now the accountId, not a header. You must know the layout from elsewhere.
        assertThat(buffer.getLong(0)).isEqualTo(1001L);
        MessageHeaderDecoder misread = new MessageHeaderDecoder().wrap(buffer, 0);
        assertThat(misread.blockLength()).isEqualTo(1001); // nonsense, and nothing checks it
        assertThat(misread.templateId()).isZero();
    }

    @Test
    void wrapWithoutHeaderNeedsTheLengthAndVersion() {
        new AccountBalanceEncoder().wrap(buffer, 0).accountId(1001L);

        // Without a header the decoder must be told the block length and version by the caller.
        AccountBalanceDecoder decoder = new AccountBalanceDecoder()
            .wrap(buffer, 0, AccountBalanceDecoder.BLOCK_LENGTH, AccountBalanceDecoder.SCHEMA_VERSION);

        assertThat(decoder.accountId()).isEqualTo(1001L);
    }

    @Test
    void theDecoderChecksTheTemplateId() {
        new MessageHeaderEncoder().wrap(buffer, 0).templateId(99).schemaId(101).blockLength(32).version(0);

        assertThatThrownBy(() -> new AccountBalanceDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder()))
            .isInstanceOf(IllegalStateException.class)
            .hasMessage("Invalid TEMPLATE_ID: 99");
    }

    @Test
    void theDecoderDoesNotCheckTheSchemaId() {
        new AccountBalanceEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder()).accountId(1001L);
        new MessageHeaderEncoder().wrap(buffer, 0).schemaId(999); // pretend it came from another schema

        AccountBalanceDecoder decoder = new AccountBalanceDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.accountId()).isEqualTo(1001L); // accepted without complaint
    }

    @Test
    void theDomainCodecChecksBoth() {
        BalanceCodec codec = new BalanceCodec();
        codec.encode(Buffers.sampleBalance(), buffer, 0);
        new MessageHeaderEncoder().wrap(buffer, 0).schemaId(999);

        assertThatThrownBy(() -> codec.decode(buffer, 0))
            .isInstanceOf(UnexpectedMessageException.class)
            .hasMessageContaining("schemaId=999")
            .extracting("schemaId", "templateId")
            .containsExactly(999, 1);
    }
}
