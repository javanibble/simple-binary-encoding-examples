package com.javanibble.module_07.section_05;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.consents.LegacyConsent;
import com.javanibble.consents.LegacyConsentReader;
import com.javanibble.consents.sbe.broken.ConsentEncoder;
import com.javanibble.consents.sbe.broken.MessageHeaderEncoder;
import com.javanibble.consents.sbe.transformed.ConsentDecoder;
import com.javanibble.consents.sbe.transformed.ConsentStatus;
import com.javanibble.module_07.support.SampleConsents;

/**
 * Module 7.5 lab – changes that break old readers, and SbeTool's version transform.
 * <ul>
 *   <li>consent-broken.xml inserts a field mid-block and changes a type. It still says id 107, version 1.</li>
 *   <li>An old reader decodes such a message without any error – and with wrong values.</li>
 *   <li>Nothing in the header can tell a good version 1 from a broken one: review schema changes instead.</li>
 *   <li>{@code sbe.schema.transform.version=107:0} regenerates a schema as an older version, dropping newer
 *       fields – but in SBE 1.42.1 it keeps newer enum values and set choices, and reports group sizes as 0.</li>
 * </ul>
 * Safe: append optional fields, group fields, var data, enum values and set choices. Unsafe: everything else.
 */
class BreakingChangesTest {

    private final ExpandableArrayBuffer buffer = SampleConsents.newBuffer();

    private void writeBrokenVersion1() {
        ConsentEncoder encoder = new ConsentEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .consentId(6001L)
            .tenantId(42L)               // inserted before customerId
            .customerId(1001L)
            .status((short) 1)
            .permissions((byte) 1)
            .expiresAtEpochSeconds(1_776_211_200) // int32 seconds where int64 milliseconds used to be
            .channelCode((short) 0);
        encoder.accountsCount(1).next().iban("NL91ABNA0417164300");
        encoder.tppName("Careless Corp");
    }

    @Test
    void theOldReaderAcceptsItWithoutComplaint() {
        writeBrokenVersion1();

        LegacyConsent consent = new LegacyConsentReader().read(buffer, 0);

        assertThat(consent.consentId()).isEqualTo(6001L);   // before the inserted field: still right
        assertThat(consent.customerId()).isNotEqualTo(1001L); // after it: shifted by 4 bytes
        assertThat(consent.tppName()).isEqualTo("Careless Corp"); // the block length happens to match, so this survives
    }

    @Test
    void theShiftIsExactlyTheInsertedField() {
        writeBrokenVersion1();

        LegacyConsent consent = new LegacyConsentReader().read(buffer, 0);

        // customerId is read from tenantId's 4 bytes followed by the low 4 bytes of the real customerId.
        assertThat(consent.customerId()).isEqualTo(42L | (1001L << 32));
    }

    @Test
    void theHeaderCannotTell() {
        assertThat(ConsentEncoder.SCHEMA_ID).isEqualTo(com.javanibble.consents.sbe.ConsentEncoder.SCHEMA_ID);
        assertThat(ConsentEncoder.SCHEMA_VERSION).isEqualTo(com.javanibble.consents.sbe.ConsentEncoder.SCHEMA_VERSION);
        assertThat(ConsentEncoder.BLOCK_LENGTH).isEqualTo(com.javanibble.consents.sbe.v0.ConsentEncoder.BLOCK_LENGTH);
    }

    @Test
    void theTransformDropsNewerFields() {
        assertThat(ConsentDecoder.SCHEMA_VERSION).isZero();
        assertThat(ConsentDecoder.BLOCK_LENGTH).isEqualTo(27);
        assertThat(Arrays.stream(ConsentDecoder.class.getMethods()).map(Method::getName))
            .contains("consentId", "tppName")
            .doesNotContain("frequencyPerDay", "redirectUri");
    }

    @Test
    void theTransformKeepsNewerEnumValues() {
        // A real version 0 consumer has no EXPIRED (see EnumEvolutionTest); the transformed one does.
        assertThat(ConsentStatus.valueOf("EXPIRED").value()).isEqualTo((short) 3);
    }

    @Test
    void theTransformLosesTheGroupSize() {
        // SBE 1.42.1: the transformed group reports an element size of 0 instead of 34. Its encoder would write
        // overlapping elements, which is why this module keeps a hand-written consent-v0.xml for the old consumer.
        assertThat(ConsentDecoder.AccountsDecoder.sbeBlockLength()).isZero();
        assertThat(com.javanibble.consents.sbe.v0.ConsentDecoder.AccountsDecoder.sbeBlockLength()).isEqualTo(34);
    }
}
