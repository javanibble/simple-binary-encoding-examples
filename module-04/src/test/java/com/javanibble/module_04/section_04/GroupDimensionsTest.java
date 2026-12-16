package com.javanibble.module_04.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.ArrayList;
import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_04.support.SampleStatements;
import com.javanibble.statements.DailyBalance;
import com.javanibble.statements.Statement;
import com.javanibble.statements.StatementCodec;
import com.javanibble.statements.sbe.AccountStatementDecoder;
import com.javanibble.statements.sbe.AccountStatementEncoder;
import com.javanibble.statements.sbe.DayGroupSizeEncoder;
import com.javanibble.statements.sbe.GroupSizeEncodingEncoder;
import com.javanibble.statements.sbe.MessageHeaderDecoder;
import com.javanibble.statements.sbe.MessageHeaderEncoder;

/**
 * Module 4.4 lab – the dimension type decides a group's header size and its limits.
 * <ul>
 *   <li>{@code dimensionType} names the composite used as the group header (blockLength + numInGroup).</li>
 *   <li>A uint16 count allows 0 to 65534 elements (65535 is the null value); a uint8 with maxValue="31", 0 to 31.</li>
 *   <li>{@code xxxCount(n)} throws for a count outside that range, before writing anything.</li>
 *   <li>The blockLength in the header lets a newer element size be skipped by older readers (Module 7.3).</li>
 * </ul>
 * Size the count type to the business limit: it documents the limit and enforces it for free.
 */
class GroupDimensionsTest {

    private final ExpandableArrayBuffer buffer = SampleStatements.newBuffer();
    private final AccountStatementEncoder encoder =
        new AccountStatementEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());

    @Test
    void theDefaultDimension() {
        assertThat(GroupSizeEncodingEncoder.ENCODED_LENGTH).isEqualTo(4);
        assertThat(AccountStatementEncoder.EntriesEncoder.countMaxValue()).isEqualTo(65_534);
    }

    @Test
    void aCustomDimension() {
        // <composite name="dayGroupSize"> blockLength uint16 + numInGroup uint8 maxValue="31"
        assertThat(DayGroupSizeEncoder.ENCODED_LENGTH).isEqualTo(3);
        assertThat(AccountStatementEncoder.DailyBalancesEncoder.sbeHeaderSize()).isEqualTo(3);
        assertThat(AccountStatementEncoder.DailyBalancesEncoder.countMaxValue()).isEqualTo((short) 31);
    }

    @Test
    void tooManyElementsAreRefused() {
        encoder.entriesCount(0);

        assertThatThrownBy(() -> encoder.dailyBalancesCount(32))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessage("count outside allowed range: count=32");
    }

    @Test
    void aNegativeCountIsRefusedToo() {
        assertThatThrownBy(() -> encoder.entriesCount(-1))
            .hasMessage("count outside allowed range: count=-1");
    }

    @Test
    void thirtyOneDaysFit() {
        List<DailyBalance> days = new ArrayList<>();
        for (int day = 1; day <= 31; day++) {
            days.add(new DailyBalance(day, day * 100L));
        }
        Statement fullMonth = new Statement(1001L, 14L, 0L, 0L, List.of(), days);
        StatementCodec codec = new StatementCodec();

        codec.encode(fullMonth, buffer, 0);

        assertThat(codec.decode(buffer, 0).dailyBalances()).hasSize(31).last().isEqualTo(new DailyBalance(31, 3_100L));
    }

    @Test
    void theDomainRefusesFirst() {
        List<DailyBalance> days = new ArrayList<>();
        for (int i = 0; i < 32; i++) {
            days.add(new DailyBalance(1 + i % 31, 0L));
        }

        // The record checks the same limit, so the error comes from the domain, not from deep inside encoding.
        assertThatThrownBy(() -> new Statement(1001L, 15L, 0L, 0L, List.of(), days))
            .hasMessage("at most 31 daily balances, got 32");
    }

    @Test
    void theHeaderCarriesTheElementSize() {
        new StatementCodec().encode(SampleStatements.january(), buffer, 0);

        AccountStatementDecoder decoder = new AccountStatementDecoder()
            .wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        decoder.entries().forEach(entry -> entry.tags().forEach(tag -> { }));
        AccountStatementDecoder.DailyBalancesDecoder days = decoder.dailyBalances();

        // Read from the wire, not from the schema – this is what makes adding fields to a group safe.
        assertThat(days.actingBlockLength()).isEqualTo(9);
        assertThat(AccountStatementDecoder.DailyBalancesDecoder.sbeBlockLength()).isEqualTo(9);
    }
}
