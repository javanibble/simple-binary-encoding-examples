package com.javanibble.module_07.section_03;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.Optional;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.consents.Consent;
import com.javanibble.consents.ConsentAccount;
import com.javanibble.consents.ConsentCodec;
import com.javanibble.consents.LegacyConsentReader;
import com.javanibble.consents.sbe.ConsentDecoder;
import com.javanibble.consents.sbe.MessageHeaderDecoder;
import com.javanibble.module_07.support.SampleConsents;

/**
 * Module 7.3 lab – groups and var data evolve the same way as the block.
 * <ul>
 *   <li>A group element grows at its end; the group header carries the sender's element size.</li>
 *   <li>Readers step from element to element by that size, so old readers skip new element fields.</li>
 *   <li>New var data is appended after the old; an old reader stops before it.</li>
 *   <li>A new reader gets "" for var data and char arrays that the sender's version didn't have.</li>
 * </ul>
 * Append, never insert: at the end of the block, of each group element, and of the var data.
 */
class EvolvingGroupsAndVarDataTest {

    private final ExpandableArrayBuffer buffer = SampleConsents.newBuffer();

    @Test
    void theGroupElementGrew() {
        assertThat(ConsentDecoder.AccountsDecoder.sbeBlockLength()).isEqualTo(37); // iban 34 + currency 3
        assertThat(com.javanibble.consents.sbe.v0.ConsentDecoder.AccountsDecoder.sbeBlockLength()).isEqualTo(34);
    }

    @Test
    void theGroupHeaderCarriesTheSendersElementSize() {
        SampleConsents.writeVersion0(buffer, 0);
        ConsentDecoder decoder = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.accounts().actingBlockLength()).isEqualTo(34); // the version 0 size, from the wire
    }

    @Test
    void anOldElementHasNoCurrency() {
        SampleConsents.writeVersion0(buffer, 0);
        ConsentDecoder decoder = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        ConsentDecoder.AccountsDecoder account = decoder.accounts().next();

        assertThat(account.iban()).isEqualTo("NL91ABNA0417164300");
        assertThat(account.currency()).isEmpty(); // not read from the next element's bytes
    }

    @Test
    void oldVarDataStillComesFirst() {
        SampleConsents.writeVersion0(buffer, 0);
        ConsentDecoder decoder = new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        decoder.accounts().forEach(ConsentDecoder.AccountsDecoder::iban);

        assertThat(decoder.tppName()).isEqualTo("Old Fintech BV");
        assertThat(decoder.redirectUri()).isEmpty(); // version 0 never wrote it
    }

    @Test
    void theOldReaderStepsOverTheNewElementFields() {
        new ConsentCodec().encode(SampleConsents.fullVersion1(), buffer, 0); // two accounts of 37 bytes each

        // Element 2 starts 37 bytes after element 1, not 34: the old reader gets the right IBAN.
        assertThat(new LegacyConsentReader().read(buffer, 0).ibans())
            .containsExactly("NL91ABNA0417164300", "GB29NWBK60161331926819");
    }

    @Test
    void theNewCodecReadsBothVersions() {
        ConsentCodec codec = new ConsentCodec();

        SampleConsents.writeVersion0(buffer, 0);
        Consent fromVersion0 = codec.decode(buffer, 0);
        codec.encode(SampleConsents.fullVersion1(), buffer, 0);
        Consent fromVersion1 = codec.decode(buffer, 0);

        assertThat(fromVersion0.accounts()).containsExactly(new ConsentAccount("NL91ABNA0417164300", Optional.empty()));
        assertThat(fromVersion0.redirectUri()).isEmpty();
        assertThat(fromVersion1.accounts()).extracting(ConsentAccount::currency)
            .containsExactly(Optional.of("EUR"), Optional.of("GBP"));
        assertThat(fromVersion1.redirectUri()).contains("https://budgetbuddy.example/callback");
    }
}
