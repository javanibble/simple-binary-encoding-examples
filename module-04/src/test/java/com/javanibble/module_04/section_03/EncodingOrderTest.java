package com.javanibble.module_04.section_03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_04.support.SampleStatements;
import com.javanibble.statements.StatementCodec;
import com.javanibble.statements.sbe.AccountStatementDecoder;
import com.javanibble.statements.sbe.AccountStatementEncoder;
import com.javanibble.statements.sbe.Direction;
import com.javanibble.statements.sbe.MessageHeaderDecoder;
import com.javanibble.statements.sbe.MessageHeaderEncoder;

/**
 * Module 4.3 lab – groups are positional, so order and counts matter.
 * <ul>
 *   <li>Groups must be written and read in schema order; the codecs only know "the current position".</li>
 *   <li>Calling a group getter again does not restart it: it reads from wherever the decoder is now.</li>
 *   <li>{@code sbeRewind()} returns the decoder to the start of the message.</li>
 *   <li>An empty group still has its header; {@code resetCountToIndex()} fixes a count that was too high.</li>
 * </ul>
 * Encode in one pass, in schema order – and let a domain check (here: balances) catch what slips through.
 */
class EncodingOrderTest {

    private final ExpandableArrayBuffer buffer = SampleStatements.newBuffer();
    private final AccountStatementEncoder encoder =
        new AccountStatementEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private AccountStatementDecoder decoder() {
        return new AccountStatementDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void groupsWrittenOutOfOrderAreMisread() {
        encoder.dailyBalancesCount(1).next().dayOfMonth((short) 5).balanceCents(42L); // dailyBalances first: wrong
        encoder.entriesCount(0);

        // The decoder reads the 3-byte dailyBalances header as the 4-byte entries header.
        AccountStatementDecoder.EntriesDecoder entries = decoder().entries();
        assertThat(entries.actingBlockLength()).isEqualTo(9); // the size of a daily balance, not an entry (25)
        assertThat(entries.count()).isEqualTo(0x0501);         // count 1 plus dayOfMonth 5 as the high byte: 1281
    }

    @Test
    void callingTheGroupGetterTwiceDoesNotRestart() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);
        AccountStatementDecoder decoder = decoder();
        decoder.entries().forEach(entry -> entry.tags().forEach(tag -> { }));

        // The decoder is now positioned at dailyBalances; entries() reads that header as if it were entries:
        // count 2 plus the first dayOfMonth (1) as the high byte.
        assertThat(decoder.entries().count()).isEqualTo(0x0102).isNotEqualTo(3);
    }

    @Test
    void sbeRewindStartsAgain() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);
        AccountStatementDecoder decoder = decoder();
        decoder.entries().forEach(entry -> entry.tags().forEach(tag -> { }));

        decoder.sbeRewind();

        assertThat(decoder.entries().count()).isEqualTo(3);
    }

    @Test
    void anEmptyGroupStillHasAHeader() {
        int written = new StatementCodec().encode(SampleStatements.quiet(), buffer, 0);

        int groupStart = MessageHeaderEncoder.ENCODED_LENGTH + AccountStatementEncoder.BLOCK_LENGTH;
        assertThat(buffer.getShort(groupStart + 2)).isZero(); // numInGroup = 0
        assertThat(written - groupStart).isEqualTo(4 + 3);   // both group headers, nothing else
        assertThat(decoder().entries().hasNext()).isFalse();
    }

    @Test
    void resetCountToIndexWhenYouRunOut() {
        AccountStatementEncoder.EntriesEncoder entries = encoder.entriesCount(5); // planned five...
        entries.next().entryId(1L).tagsCount(0);
        entries.next().entryId(2L).tagsCount(0); // ...but only two were available

        int count = entries.resetCountToIndex(); // rewrites numInGroup in the header already written
        encoder.dailyBalancesCount(0);

        assertThat(count).isEqualTo(2);
        assertThat(decoder().entries().count()).isEqualTo(2);
    }

    @Test
    void theDecoderKnowsTheTotalLengthOnlyAfterWalking() {
        int written = new StatementCodec().encode(SampleStatements.january(), buffer, 0);
        AccountStatementDecoder decoder = decoder();

        assertThat(decoder.encodedLength()).isEqualTo(AccountStatementDecoder.BLOCK_LENGTH); // nothing walked yet
        assertThat(decoder.sbeDecodedLength()).isEqualTo(written - MessageHeaderDecoder.ENCODED_LENGTH); // walks it all
    }

    @Test
    void aCountThatIsTooHighIsCaughtByTheDomain() {
        encoder.accountId(1001L).openingBalanceCents(0L).closingBalanceCents(100L);
        AccountStatementEncoder.EntriesEncoder entries = encoder.entriesCount(2); // promises two entries...
        entries.next().entryId(1L).amountCents(100L).direction(Direction.CREDIT).bookedAtEpochMillis(0L).tagsCount(0);
        encoder.dailyBalancesCount(0); // ...but writes one, and forgets resetCountToIndex()

        // SBE reads "entry 2" from the dailyBalances header and the zeros after it. Entry's own rule rejects it.
        assertThatThrownBy(() -> new StatementCodec().decode(buffer, 0))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("amountCents must be positive: 0");
    }
}
