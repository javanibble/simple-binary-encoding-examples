package com.javanibble.module_02.section_05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_02.support.SampleAuthorisations;
import com.javanibble.payments.AuthorisationCodec;
import com.javanibble.payments.FieldOutOfRangeException;
import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MessageHeaderEncoder;
import com.javanibble.payments.sbe.MetaAttribute;

/**
 * Module 2.5 lab – custom types and the metadata the codecs expose.
 * <ul>
 *   <li>A {@code <type>} gives a primitive a name, a range ({@code minValue}/{@code maxValue}) and a description.</li>
 *   <li>The codec exposes the range as static methods, but never enforces it.</li>
 *   <li>Field attributes such as {@code semanticType} come back through {@code xxxMetaAttribute(...)}.</li>
 *   <li>Field ids from the schema are available too, e.g. for logging or tag-value bridges.</li>
 * </ul>
 * Treat schema ranges as a contract you enforce yourself, at one place, before encoding.
 */
class CustomTypesTest {

    private final UnsafeBuffer buffer = SampleAuthorisations.newBuffer();

    @Test
    void theRangeComesFromTheCustomType() {
        // <type name="AmountMinor" primitiveType="int64" minValue="1" maxValue="99999999999"/>
        assertThat(CardAuthorisationEncoder.amountMinorMinValue()).isEqualTo(1L);
        assertThat(CardAuthorisationEncoder.amountMinorMaxValue()).isEqualTo(99_999_999_999L);
        assertThat(CardAuthorisationEncoder.merchantCategoryMaxValue()).isEqualTo(9_999);
    }

    @Test
    void theEncoderIgnoresTheRange() {
        new CardAuthorisationEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder())
            .amountMinor(0L);  // below minValue=1

        CardAuthorisationDecoder decoder =
            new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.amountMinor()).isZero(); // written and read back without a word
    }

    @Test
    void theDomainCodecEnforcesTheRange() {
        AuthorisationCodec codec = new AuthorisationCodec();

        assertThatThrownBy(() -> codec.encode(SampleAuthorisations.coffeeFor(0L), buffer, 0))
            .isInstanceOf(FieldOutOfRangeException.class)
            .hasMessage("amountMinor must be between 1 and 99999999999: 0")
            .extracting("field", "min")
            .containsExactly("amountMinor", 1L);

        assertThat(buffer.getLong(0)).isZero(); // checked before anything was written
    }

    @Test
    void semanticTypesAreMetadata() {
        assertThat(CardAuthorisationEncoder.amountMinorMetaAttribute(MetaAttribute.SEMANTIC_TYPE)).isEqualTo("Amt");
        assertThat(CardAuthorisationEncoder.currencyMetaAttribute(MetaAttribute.SEMANTIC_TYPE)).isEqualTo("Currency");
        assertThat(CardAuthorisationEncoder.terminalIdMetaAttribute(MetaAttribute.SEMANTIC_TYPE)).isEmpty(); // not set
    }

    @Test
    void fieldIdsComeFromTheSchema() {
        assertThat(CardAuthorisationEncoder.authorisationIdId()).isEqualTo(1);
        assertThat(CardAuthorisationEncoder.merchantNameId()).isEqualTo(11);
        assertThat(CardAuthorisationEncoder.amountMinorSinceVersion()).isZero(); // Module 7 changes this
    }

    @Test
    void charactersHaveARangeToo() {
        // A char is a printable US-ASCII byte; 0 is reserved as the null/padding value.
        assertThat(CardAuthorisationEncoder.currencyMinValue()).isEqualTo((byte) 32);
        assertThat(CardAuthorisationEncoder.currencyMaxValue()).isEqualTo((byte) 126);
        assertThat(CardAuthorisationEncoder.currencyCharacterEncoding()).isEqualTo("US-ASCII");
    }
}
