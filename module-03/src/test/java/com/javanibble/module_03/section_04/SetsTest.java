package com.javanibble.module_03.section_04;

import static org.assertj.core.api.Assertions.assertThat;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_03.support.SampleTransfers;
import com.javanibble.transfers.CreditTransfer;
import com.javanibble.transfers.TransferCodec;
import com.javanibble.transfers.TransferOption;
import com.javanibble.transfers.sbe.CreditTransferDecoder;
import com.javanibble.transfers.sbe.CreditTransferEncoder;
import com.javanibble.transfers.sbe.MessageHeaderDecoder;
import com.javanibble.transfers.sbe.MessageHeaderEncoder;
import com.javanibble.transfers.sbe.TransferFlagsDecoder;
import com.javanibble.transfers.sbe.TransferFlagsEncoder;

/**
 * Module 3.4 lab – a set packs yes/no choices into the bits of one integer.
 * <ul>
 *   <li>{@code <choice name="instant">1</choice>} means bit 1 (value 2); a uint8 set holds up to 8 choices.</li>
 *   <li>The set encoder sets one bit at a time and leaves the others alone, so {@code clear()} first.</li>
 *   <li>{@code getRaw()} and {@code setRaw()} work with all bits at once.</li>
 *   <li>Static helpers test or change a bit in a raw value, without a buffer.</li>
 * </ul>
 * A set costs one byte for up to eight booleans; eight boolean fields would cost eight.
 */
class SetsTest {

    private final UnsafeBuffer buffer = SampleTransfers.newBuffer();
    private final CreditTransferEncoder encoder =
        new CreditTransferEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private TransferFlagsDecoder flags() {
        return new CreditTransferDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder()).flags();
    }

    @Test
    void eachChoiceIsABit() {
        encoder.flags().clear().urgent(true).payeeConfirmed(true); // bits 0 and 2

        assertThat(flags().urgent()).isTrue();
        assertThat(flags().instant()).isFalse();
        assertThat(flags().getRaw()).isEqualTo((short) 0b0000_0101);
    }

    @Test
    void settingABitLeavesTheOthersAlone() {
        encoder.flags().clear().urgent(true).instant(true);

        encoder.flags().urgent(false); // only bit 0 changes

        assertThat(flags().getRaw()).isEqualTo((short) 0b0000_0010);
    }

    @Test
    void withoutClearOldBitsSurvive() {
        encoder.flags().setRaw((short) 0b0000_1000); // left over from an earlier message in this buffer

        encoder.flags().urgent(true); // no clear()

        assertThat(flags().sanctionsChecked()).isTrue(); // stale!
        assertThat(flags().getRaw()).isEqualTo((short) 0b0000_1001);
    }

    @Test
    void anEmptySet() {
        encoder.flags().clear();

        assertThat(flags().isEmpty()).isTrue();
        assertThat(flags()).hasToString("{}");
    }

    @Test
    void unknownBitsAreKeptButNotNamed() {
        encoder.flags().setRaw((short) 0b1000_0001); // bit 7 has no choice in this schema version

        assertThat(flags().urgent()).isTrue();
        assertThat(flags().getRaw()).isEqualTo((short) 0x81);
        assertThat(flags()).hasToString("{urgent}"); // toString lists only known choices
    }

    @Test
    void staticHelpersWorkOnRawBits() {
        byte bits = TransferFlagsEncoder.instant((byte) 0, true);
        bits = TransferFlagsEncoder.sanctionsChecked(bits, true);

        assertThat(bits).isEqualTo((byte) 0b0000_1010);
        assertThat(TransferFlagsDecoder.instant(bits)).isTrue();
        assertThat(TransferFlagsDecoder.urgent(bits)).isFalse();
    }

    @Test
    void theDomainCodecMapsTheSetToAnEnumSet() {
        TransferCodec codec = new TransferCodec();
        codec.encode(SampleTransfers.swiftInUsd(), buffer, 0); // URGENT and SANCTIONS_CHECKED
        codec.encode(SampleTransfers.sepaInstant(), buffer, 0); // INSTANT and PAYEE_CONFIRMED, same buffer

        CreditTransfer decoded = codec.decode(buffer, 0);

        // The codec calls clear() first, so nothing from the first message leaks into the second.
        assertThat(decoded.options()).containsExactlyInAnyOrder(TransferOption.INSTANT, TransferOption.PAYEE_CONFIRMED);
        assertThat(flags()).hasToString("{instant,payeeConfirmed}");
    }
}
