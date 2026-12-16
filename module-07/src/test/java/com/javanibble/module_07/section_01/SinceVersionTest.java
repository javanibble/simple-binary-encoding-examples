package com.javanibble.module_07.section_01;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;
import java.util.OptionalInt;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.consents.Consent;
import com.javanibble.consents.ConsentCodec;
import com.javanibble.consents.sbe.ConsentDecoder;
import com.javanibble.consents.sbe.ConsentEncoder;
import com.javanibble.consents.sbe.MessageHeaderDecoder;
import com.javanibble.module_07.support.SampleConsents;

/**
 * Module 7.1 lab – a new reader meets an old message.
 * <ul>
 *   <li>New fields carry {@code sinceVersion="1"} and go at the end of the block, so old offsets never move.</li>
 *   <li>The header tells the decoder the sender's version and block length; it becomes the "acting version".</li>
 *   <li>A getter for a field newer than the acting version returns the null value without touching the buffer.</li>
 *   <li>Compare {@code actingVersion()} with {@code xxxSinceVersion()} to ask "was this field sent?".</li>
 * </ul>
 * Make every added field optional: "not sent" must have a value that means nothing.
 */
class SinceVersionTest {

    private final ExpandableArrayBuffer buffer = SampleConsents.newBuffer();

    private ConsentDecoder decodeVersion0Message() {
        SampleConsents.writeVersion0(buffer, 0);
        return new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void theSchemaRecordsWhenEachFieldArrived() {
        assertThat(ConsentEncoder.SCHEMA_VERSION).isEqualTo(1);
        assertThat(ConsentEncoder.consentIdSinceVersion()).isZero();
        assertThat(ConsentEncoder.frequencyPerDaySinceVersion()).isEqualTo(1);
    }

    @Test
    void newFieldsAreAppendedToTheBlock() {
        assertThat(ConsentEncoder.frequencyPerDayEncodingOffset()).isEqualTo(27); // the end of the version 0 block
        assertThat(ConsentEncoder.lastActionEpochMillisEncodingOffset()).isEqualTo(29);
        assertThat(ConsentEncoder.BLOCK_LENGTH).isEqualTo(37);                    // 27 + 2 + 8
    }

    @Test
    void theHeaderGivesTheActingVersion() {
        ConsentDecoder decoder = decodeVersion0Message();
        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);

        assertThat(decoder.actingVersion()).isZero().isEqualTo(header.version());
        assertThat(header.blockLength()).isEqualTo(27);   // the sender's block, which the decoder now uses
        assertThat(decoder.consentId()).isEqualTo(4001L); // version 0 fields read as normal
    }

    @Test
    void newerFieldsReadAsTheNullValue() {
        ConsentDecoder decoder = decodeVersion0Message();

        boolean sent = decoder.actingVersion() >= ConsentDecoder.frequencyPerDaySinceVersion();

        assertThat(sent).isFalse();
        assertThat(decoder.frequencyPerDay()).isEqualTo(ConsentDecoder.frequencyPerDayNullValue()); // 65535
        assertThat(decoder.lastActionEpochMillis()).isEqualTo(Long.MIN_VALUE);
    }

    @Test
    void theNullValueIsReturnedNotRead() {
        SampleConsents.writeVersion0(buffer, 0);
        int afterVersion0Block = MessageHeaderDecoder.ENCODED_LENGTH + 27;
        // Bytes 27-28 of the block belong to the accounts group header in a version 0 message.

        ConsentDecoder decoder = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(buffer.getShort(afterVersion0Block)).isEqualTo((short) 34); // the group's blockLength...
        assertThat(decoder.frequencyPerDay()).isEqualTo(65_535);               // ...is not misread as the frequency
    }

    @Test
    void theDomainCodecMapsMissingToEmpty() {
        SampleConsents.writeVersion0(buffer, 0);

        Consent consent = new ConsentCodec().decode(buffer, 0);

        assertThat(consent.frequencyPerDay()).isEqualTo(OptionalInt.empty());
        assertThat(consent.lastActionAt()).isEqualTo(Optional.empty());
        assertThat(consent.tppName()).isEqualTo("Old Fintech BV");
    }

    @Test
    void aVersion1MessageHasEverything() {
        ConsentCodec codec = new ConsentCodec();

        codec.encode(SampleConsents.fullVersion1(), buffer, 0);

        assertThat(codec.decode(buffer, 0)).isEqualTo(SampleConsents.fullVersion1());
        assertThat(new MessageHeaderDecoder().wrap(buffer, 0).version()).isEqualTo(1);
    }
}
