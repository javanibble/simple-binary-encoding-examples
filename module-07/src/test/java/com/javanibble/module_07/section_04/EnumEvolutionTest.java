package com.javanibble.module_07.section_04;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.consents.ConsentCodec;
import com.javanibble.consents.LegacyConsent;
import com.javanibble.consents.LegacyConsentReader;
import com.javanibble.consents.sbe.v0.ConsentDecoder;
import com.javanibble.consents.sbe.v0.ConsentStatus;
import com.javanibble.consents.sbe.v0.MessageHeaderDecoder;
import com.javanibble.module_07.support.SampleConsents;

/**
 * Module 7.4 lab – new enum values, new set choices, and deprecated fields.
 * <ul>
 *   <li>A new enum value is a new number on the wire; an old decoder has never heard of it.</li>
 *   <li>By default the getter would throw; codecs generated with {@code sbe.decode.unknown.enum.values=true}
 *       return {@code SBE_UNKNOWN} instead, and {@code statusRaw()} still gives the number.</li>
 *   <li>A new set choice is a new bit; old decoders ignore it, and their toString does not show it.</li>
 *   <li>{@code deprecated="1"} is documentation only: the field keeps its bytes and its getter.</li>
 * </ul>
 * Generate consumer codecs with unknown-enum decoding on, and decide what "unknown" means in your domain.
 */
class EnumEvolutionTest {

    private final ExpandableArrayBuffer buffer = SampleConsents.newBuffer();

    private ConsentDecoder oldDecoderOnAVersion1Message() {
        new ConsentCodec().encode(SampleConsents.expiredWithPayments(), buffer, 0); // EXPIRED, INITIATE_PAYMENTS
        return new ConsentDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void anUnknownValueDecodesAsSbeUnknown() {
        ConsentDecoder old = oldDecoderOnAVersion1Message();

        assertThat(old.status()).isEqualTo(ConsentStatus.SBE_UNKNOWN);
        assertThat(old.statusRaw()).isEqualTo((short) 3); // EXPIRED's number, which version 0 can't name
    }

    @Test
    void theVersion0EnumHasNoExpired() {
        assertThat(ConsentStatus.values()).extracting(Enum::name)
            .containsExactly("AWAITING_AUTHORISATION", "AUTHORISED", "REVOKED", "SBE_UNKNOWN", "NULL_VAL");
    }

    @Test
    void anUnknownChoiceIsIgnored() {
        ConsentDecoder old = oldDecoderOnAVersion1Message();

        assertThat(old.permissions().readAccounts()).isTrue();
        assertThat(old.permissions().getRaw()).isEqualTo((short) 0b0000_1001); // bit 3 is there...
        assertThat(old.permissions()).hasToString("{readAccounts}");            // ...but has no name
    }

    @Test
    void theLegacyReaderMapsUnknownToAWord() {
        new ConsentCodec().encode(SampleConsents.expiredWithPayments(), buffer, 0);

        LegacyConsent consent = new LegacyConsentReader().read(buffer, 0);

        assertThat(consent.state()).isEqualTo("UNKNOWN");
        assertThat(consent.permissions()).containsExactly("READ_ACCOUNTS");
    }

    @Test
    void theNewCodecKnowsEverything() {
        ConsentCodec codec = new ConsentCodec();
        codec.encode(SampleConsents.expiredWithPayments(), buffer, 0);

        assertThat(codec.decode(buffer, 0)).isEqualTo(SampleConsents.expiredWithPayments());
    }

    @Test
    void deprecatedIsOnlyDocumentation() {
        // channelCode has deprecated="1" in version 1, yet the codec still has the field at the same offset.
        assertThat(com.javanibble.consents.sbe.ConsentEncoder.channelCodeEncodingOffset())
            .isEqualTo(com.javanibble.consents.sbe.v0.ConsentEncoder.channelCodeEncodingOffset())
            .isEqualTo(26);
    }
}
