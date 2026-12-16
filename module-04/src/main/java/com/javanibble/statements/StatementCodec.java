package com.javanibble.statements;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.statements.sbe.AccountStatementDecoder;
import com.javanibble.statements.sbe.AccountStatementEncoder;
import com.javanibble.statements.sbe.Direction;
import com.javanibble.statements.sbe.MessageHeaderDecoder;
import com.javanibble.statements.sbe.MessageHeaderEncoder;

/**
 * Converts {@link Statement} values to and from SBE messages with repeating groups.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>It writes and reads in exactly the schema's order: fixed fields, then {@code entries} (each with its
 *       {@code tags}), then {@code dailyBalances} (Module 4.3).</li>
 *   <li>It reads every nested {@code tags} group fully before moving to the next entry, which the wire format
 *       requires (Module 4.2).</li>
 *   <li>It returns the full encoded length, which for a message with groups is only known after the last element
 *       is written (Module 4.1).</li>
 * </ul>
 */
public final class StatementCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final AccountStatementEncoder encoder = new AccountStatementEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final AccountStatementDecoder decoder = new AccountStatementDecoder();

    /** Writes the header and the statement at {@code offset}; returns the number of bytes written. */
    public int encode(Statement statement, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(statement, "statement");
        Objects.requireNonNull(buffer, "buffer");

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .accountId(statement.accountId())
            .statementNo(statement.statementNo())
            .openingBalanceCents(statement.openingBalanceCents())
            .closingBalanceCents(statement.closingBalanceCents());

        AccountStatementEncoder.EntriesEncoder entries = encoder.entriesCount(statement.entries().size());
        for (Entry entry : statement.entries()) {
            entries.next()
                .entryId(entry.entryId())
                .amountCents(entry.amountCents())
                .direction(entry.direction() == Entry.Direction.CREDIT ? Direction.CREDIT : Direction.DEBIT)
                .bookedAtEpochMillis(entry.bookedAt().toEpochMilli());
            AccountStatementEncoder.EntriesEncoder.TagsEncoder tags = entries.tagsCount(entry.tags().size());
            for (String tag : entry.tags()) {
                tags.next().code(tag);
            }
        }

        AccountStatementEncoder.DailyBalancesEncoder days = encoder.dailyBalancesCount(statement.dailyBalances().size());
        for (DailyBalance day : statement.dailyBalances()) {
            days.next().dayOfMonth((short) day.dayOfMonth()).balanceCents(day.balanceCents());
        }

        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** Reads the statement at {@code offset}. */
    public Statement decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        long accountId = decoder.accountId();
        long statementNo = decoder.statementNo();
        long opening = decoder.openingBalanceCents();
        long closing = decoder.closingBalanceCents();

        List<Entry> entries = new ArrayList<>();
        for (AccountStatementDecoder.EntriesDecoder entry : decoder.entries()) {
            long entryId = entry.entryId();
            long amount = entry.amountCents();
            Entry.Direction direction = entry.direction() == Direction.CREDIT ? Entry.Direction.CREDIT : Entry.Direction.DEBIT;
            Instant bookedAt = Instant.ofEpochMilli(entry.bookedAtEpochMillis());
            List<String> tags = new ArrayList<>();
            for (AccountStatementDecoder.EntriesDecoder.TagsDecoder tag : entry.tags()) {
                tags.add(tag.code());
            }
            entries.add(new Entry(entryId, direction, amount, bookedAt, tags));
        }

        List<DailyBalance> days = new ArrayList<>();
        for (AccountStatementDecoder.DailyBalancesDecoder day : decoder.dailyBalances()) {
            days.add(new DailyBalance(day.dayOfMonth(), day.balanceCents()));
        }

        return new Statement(accountId, statementNo, opening, closing, entries, days);
    }
}
