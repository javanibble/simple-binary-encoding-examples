package com.javanibble.module_02.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_02.support.SampleAuthorisations;
import com.javanibble.payments.sbe.CardAuthorisationDecoder;
import com.javanibble.payments.sbe.CardAuthorisationEncoder;
import com.javanibble.payments.sbe.MessageHeaderDecoder;
import com.javanibble.payments.sbe.MessageHeaderEncoder;

/**
 * Module 2.4 lab – fixed-length character arrays.
 * <ul>
 *   <li>{@code primitiveType="char" length="22"} always takes 22 bytes; shorter text is padded with zero bytes.</li>
 *   <li>The String getter stops at the first zero byte; a value that fills the array has no terminator at all.</li>
 *   <li>Text that is too long throws; text that is not US-ASCII is written as '?'.</li>
 *   <li>Byte-level access ({@code merchantName(i)}, {@code getMerchantName(byte[], int)}) avoids creating Strings.</li>
 * </ul>
 * Use char arrays for short codes with a known maximum; Module 5 covers text of any length.
 */
class FixedLengthStringsTest {

    private final UnsafeBuffer buffer = SampleAuthorisations.newBuffer();
    private final CardAuthorisationEncoder encoder =
        new CardAuthorisationEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private CardAuthorisationDecoder decoder() {
        return new CardAuthorisationDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void shorterTextIsPaddedWithZeroBytes() {
        encoder.merchantName("Cafe");

        int start = MessageHeaderEncoder.ENCODED_LENGTH + CardAuthorisationEncoder.merchantNameEncodingOffset();
        assertThat(buffer.getByte(start + 3)).isEqualTo((byte) 'e');
        assertThat(buffer.getByte(start + 4)).isZero();  // padding starts here
        assertThat(buffer.getByte(start + 21)).isZero(); // ...and runs to the last of the 22 bytes
        assertThat(decoder().merchantName()).isEqualTo("Cafe");
    }

    @Test
    void textThatFillsTheArrayHasNoTerminator() {
        String exactly22 = "Fresh Market Rotterdam";

        encoder.merchantName(exactly22);

        assertThat(exactly22).hasSize(CardAuthorisationEncoder.merchantNameLength());
        assertThat(decoder().merchantName()).isEqualTo(exactly22);
    }

    @Test
    void tooLongTextIsRejected() {
        assertThatThrownBy(() -> encoder.merchantName("Fresh Market Amsterdam Centraal"))
            .isInstanceOf(IndexOutOfBoundsException.class)
            .hasMessage("String too large for copy: byte length=31");
    }

    @Test
    void spacesAreKeptButZerosEndTheText() {
        encoder.currency("EU");        // two letters, one zero byte
        encoder.maskedPan("4921 ");    // the trailing space is a real character

        assertThat(decoder().currency()).isEqualTo("EU");
        assertThat(decoder().maskedPan()).isEqualTo("4921 "); // no trimming
    }

    @Test
    void nonAsciiBecomesAQuestionMark() {
        encoder.merchantName("Café Zürich");

        // characterEncoding="US-ASCII": é and ü have no ASCII byte.
        assertThat(decoder().merchantName()).isEqualTo("Caf? Z?rich");
    }

    @Test
    void byteLevelAccessWithoutStrings() {
        encoder.currency("EUR");

        byte[] dst = new byte[3];
        int copied = decoder().getCurrency(dst, 0);

        assertThat(copied).isEqualTo(3);
        assertThat(dst).containsExactly('E', 'U', 'R');
        assertThat(decoder().currency(2)).isEqualTo((byte) 'R');
    }

    @Test
    void theArrayIsAppendableToo() {
        encoder.maskedPan("492181******1234");

        StringBuilder line = new StringBuilder("Card ");
        decoder().getMaskedPan(line); // appends without an intermediate String

        assertThat(line).hasToString("Card 492181******1234");
    }
}
