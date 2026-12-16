package com.javanibble.module_07.section_02;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.consents.ConsentCodec;
import com.javanibble.consents.LegacyConsent;
import com.javanibble.consents.LegacyConsentReader;
import com.javanibble.consents.sbe.v0.ConsentDecoder;
import com.javanibble.consents.sbe.v0.MessageHeaderDecoder;
import com.javanibble.module_07.support.SampleConsents;

/**
 * Module 7.2 lab – an old reader meets a new message.
 * <ul>
 *   <li>The version 0 decoder knows a 27-byte block; the version 1 message has 37 bytes.</li>
 *   <li>Wrapped with the header's block length, it starts the groups after all 37 bytes and never sees the extra 10.</li>
 *   <li>Wrapped with its own BLOCK_LENGTH, it starts the groups 10 bytes early and misreads them.</li>
 * </ul>
 * Always wrap with the header's blockLength and version – {@code wrapAndApplyHeader} does exactly that.
 */
class OldDecoderNewMessageTest {

    private final ExpandableArrayBuffer buffer = SampleConsents.newBuffer();

    @Test
    void theOldReaderIgnoresWhatItDoesNotKnow() {
        new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0);

        LegacyConsent consent = new LegacyConsentReader().read(buffer, 0);

        assertThat(consent.consentId()).isEqualTo(5001L);
        assertThat(consent.state()).isEqualTo("AUTHORISED");
        assertThat(consent.ibans()).containsExactly("NL91ABNA0417164300", "GB29NWBK60161331926819");
        assertThat(consent.tppName()).isEqualTo("Budget Buddy Ltd");
    }

    @Test
    void theSendersBlockIsLargerThanItsOwn() {
        new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0);

        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);
        ConsentDecoder old = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, header);

        assertThat(ConsentDecoder.BLOCK_LENGTH).isEqualTo(27);
        assertThat(header.blockLength()).isEqualTo(37);
        assertThat(old.actingVersion()).isEqualTo(1); // newer than the decoder itself
        assertThat(old.encodedLength()).isEqualTo(37); // the decoder's position is after all 37 bytes
    }

    @Test
    void wrappingWithItsOwnBlockLengthBreaksTheGroups() {
        new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0);

        ConsentDecoder wrong = new ConsentDecoder()
            .wrap(buffer, MessageHeaderDecoder.ENCODED_LENGTH, ConsentDecoder.BLOCK_LENGTH, ConsentDecoder.SCHEMA_VERSION);

        assertThat(wrong.consentId()).isEqualTo(5001L);             // fixed fields still line up...
        assertThat(wrong.accounts().count()).isNotEqualTo(2);       // ...but the group header is read from the new fields
    }

    @Test
    void theTrailingVarDataIsNeverRead() {
        int written = new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0);
        ConsentDecoder old = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        old.accounts().forEach(ConsentDecoder.AccountsDecoder::iban);

        assertThat(old.tppName()).isEqualTo("Budget Buddy Ltd");

        // redirectUri follows, but version 0 has no getter for it: its bytes are simply left behind.
        String redirectUri = "https://budgetbuddy.example/callback";
        assertThat(written - old.limit()).isEqualTo(4 + redirectUri.length());
    }

    @Test
    void theOldReaderSeesTheDeprecatedFieldAsZero() {
        new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0);

        ConsentDecoder old = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        // Version 1 deprecated channelCode but still writes the byte, so version 0 reads a value, not garbage.
        assertThat(old.channelCode()).isZero();
    }
}
