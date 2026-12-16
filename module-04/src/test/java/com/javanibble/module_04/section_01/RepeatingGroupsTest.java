package com.javanibble.module_04.section_01;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;
import java.util.NoSuchElementException;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_04.support.SampleStatements;
import com.javanibble.statements.Statement;
import com.javanibble.statements.StatementCodec;
import com.javanibble.statements.sbe.AccountStatementDecoder;
import com.javanibble.statements.sbe.AccountStatementEncoder;
import com.javanibble.statements.sbe.MessageHeaderDecoder;
import com.javanibble.statements.sbe.MessageHeaderEncoder;

/**
 * Module 4.1 lab – a repeating group is a counted list of fixed-size elements.
 * <ul>
 *   <li>{@code xxxCount(n)} writes a group header (element size + count); then call {@code next()} n times.</li>
 *   <li>The decoder's group is both an Iterable and an Iterator: use for-each, or hasNext()/next().</li>
 *   <li>Groups follow the block, so the message length is known only after the last element.</li>
 * </ul>
 * Decide the count before you write the first element; Module 4.3 shows what to do if it changes.
 */
class RepeatingGroupsTest {

    private final ExpandableArrayBuffer buffer = SampleStatements.newBuffer();
    private final AccountStatementEncoder encoder =
        new AccountStatementEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    private AccountStatementDecoder decoder() {
        return new AccountStatementDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void countThenNext() {
        AccountStatementEncoder.EntriesEncoder entries = encoder.accountId(1001L).entriesCount(2);
        entries.next().entryId(1L).amountCents(500L).tagsCount(0);
        entries.next().entryId(2L).amountCents(700L).tagsCount(0); // the same flyweight, moved on
        encoder.dailyBalancesCount(0);

        AccountStatementDecoder.EntriesDecoder decoded = decoder().entries();

        assertThat(decoded.count()).isEqualTo(2);
        assertThat(decoded.next().amountCents()).isEqualTo(500L);
    }

    @Test
    void nextPastTheCountThrows() {
        AccountStatementEncoder.EntriesEncoder entries = encoder.entriesCount(1);
        entries.next();

        assertThatThrownBy(entries::next).isInstanceOf(NoSuchElementException.class);
    }

    @Test
    void forEachOverTheDecoder() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);

        List<Long> ids = new ArrayList<>();
        for (AccountStatementDecoder.EntriesDecoder entry : decoder().entries()) {
            ids.add(entry.entryId());
            entry.tags().forEach(tag -> { }); // nested groups must be read (or skipped) too – Module 4.2
        }

        assertThat(ids).containsExactly(1L, 2L, 3L);
    }

    @Test
    void hasNextAndNext() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);
        AccountStatementDecoder.EntriesDecoder entries = decoder().entries();

        long total = 0;
        while (entries.hasNext()) {
            total += entries.next().amountCents();
            entries.tags().forEach(tag -> { });
        }

        assertThat(total).isEqualTo(550_000L);
        assertThatThrownBy(entries::next).isInstanceOf(NoSuchElementException.class); // past the count
    }

    @Test
    void theGroupHeaderOnTheWire() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);

        int groupStart = MessageHeaderEncoder.ENCODED_LENGTH + AccountStatementEncoder.BLOCK_LENGTH;

        assertThat(buffer.getShort(groupStart)).isEqualTo((short) 25);    // blockLength of one entry
        assertThat(buffer.getShort(groupStart + 2)).isEqualTo((short) 3); // numInGroup
        assertThat(AccountStatementEncoder.EntriesEncoder.sbeHeaderSize()).isEqualTo(4);
    }

    @Test
    void theLengthGrowsWithTheElements() {
        StatementCodec codec = new StatementCodec();

        int quiet = codec.encode(SampleStatements.quiet(), buffer, 0);
        int january = codec.encode(SampleStatements.january(), buffer, 0);

        assertThat(quiet).isEqualTo(8 + 28 + 4 + 3); // header + block + two empty group headers
        // + 3 entries (25 bytes each) + 3 tag headers (4) + 3 tags (8) + 2 daily balances (9)
        assertThat(january).isEqualTo(quiet + 75 + 12 + 24 + 18).isEqualTo(172);
    }

    @Test
    void theDomainCodecRoundTrips() {
        StatementCodec codec = new StatementCodec();

        codec.encode(SampleStatements.january(), buffer, 0);
        Statement decoded = codec.decode(buffer, 0);

        assertThat(decoded).isEqualTo(SampleStatements.january());
        assertThat(decoded.totalDebitsCents()).isEqualTo(150_000L);
    }
}
