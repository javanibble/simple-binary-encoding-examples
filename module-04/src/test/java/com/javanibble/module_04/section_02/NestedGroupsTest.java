package com.javanibble.module_04.section_02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.ArrayList;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_04.support.SampleStatements;
import com.javanibble.statements.StatementCodec;
import com.javanibble.statements.sbe.AccountStatementDecoder;
import com.javanibble.statements.sbe.MessageHeaderDecoder;

/**
 * Module 4.2 lab – a group inside a group.
 * <ul>
 *   <li>Each entry is followed by its own tags group: header, then that entry's tags.</li>
 *   <li>Decoding walks the bytes in order, so an entry's tags must be read – or skipped – before {@code next()}.</li>
 *   <li>Forgetting that gives no exception, just wrong values (Module 8 turns it into an exception).</li>
 *   <li>{@code sbeSkip()} moves past an element, nested groups included, without reading it.</li>
 * </ul>
 * Mirror the schema's nesting with nested loops, in both the encoder and the decoder.
 */
class NestedGroupsTest {

    private final ExpandableArrayBuffer buffer = SampleStatements.newBuffer();

    private AccountStatementDecoder decoder() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);
        return new AccountStatementDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
    }

    @Test
    void nestedLoopsReadEverything() {
        List<String> lines = new ArrayList<>();

        for (AccountStatementDecoder.EntriesDecoder entry : decoder().entries()) {
            for (AccountStatementDecoder.EntriesDecoder.TagsDecoder tag : entry.tags()) {
                lines.add(entry.entryId() + ":" + tag.code());
            }
        }

        assertThat(lines).containsExactly("1:SALARY", "1:INCOME", "2:RENT"); // entry 3 has no tags
    }

    @Test
    void eachElementHasItsOwnNestedCount() {
        List<Integer> counts = new ArrayList<>();

        for (AccountStatementDecoder.EntriesDecoder entry : decoder().entries()) {
            AccountStatementDecoder.EntriesDecoder.TagsDecoder tags = entry.tags();
            counts.add(tags.count());
            tags.forEach(tag -> { });
        }

        assertThat(counts).containsExactly(2, 1, 0);
    }

    @Test
    void skippingTheNestedGroupReadsGarbage() {
        AccountStatementDecoder.EntriesDecoder entries = decoder().entries();
        entries.next(); // entry 1 – its 2 tags are never read

        long secondId = entries.next().entryId();

        // The decoder thought entry 2 started right after entry 1's fields, where entry 1's tags really are.
        assertThat(secondId).isNotEqualTo(2L);
    }

    @Test
    void sbeSkipMovesPastANestedGroup() {
        AccountStatementDecoder.EntriesDecoder entries = decoder().entries();
        entries.next().sbeSkip(); // skips entry 1's fields AND its tags

        assertThat(entries.next().entryId()).isEqualTo(2L);
    }

    @Test
    void readFieldsBeforeTheNestedGroup() {
        AccountStatementDecoder.EntriesDecoder entry = decoder().entries().next();

        entry.tags().forEach(tag -> { }); // walk the tags first...

        // ...fixed fields are read at the element's own offset, so they still work afterwards.
        assertThat(entry.entryId()).isEqualTo(1L);
        assertThat(entry.amountCents()).isEqualTo(400_000L);
    }
}
