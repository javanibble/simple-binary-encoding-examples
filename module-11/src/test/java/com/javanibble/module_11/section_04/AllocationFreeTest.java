package com.javanibble.module_11.section_04;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.file.Path;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.agrona.collections.Long2LongHashMap;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javanibble.ledger.BalanceSheet;
import com.javanibble.ledger.LedgerJournal;
import com.javanibble.ledger.Posting;
import com.javanibble.ledger.PostingCodec;
import com.javanibble.module_11.support.Allocations;
import com.javanibble.module_11.support.SamplePostings;

/**
 * Module 11.4 lab – an allocation-free hot path, measured rather than assumed.
 * <ul>
 *   <li>Reused flyweights read and write in place: encoding and replaying allocate zero bytes.</li>
 *   <li>Turning each message into an object is convenient, and it allocates for every message.</li>
 *   <li>Boxed collections allocate too; Agrona's primitive maps such as {@code Long2LongHashMap} do not.</li>
 *   <li>Measure after a warm-up, so class loading and first-time setup are not counted.</li>
 * </ul>
 * Rule of thumb: allocate at start-up, then reuse; the garbage collector then has nothing to do on the hot path.
 */
class AllocationFreeTest {

    private static final int POSTINGS = 1_000;
    private static final int ACCOUNTS = 10;

    @TempDir
    private Path dir;

    private LedgerJournal journal;

    @BeforeEach
    void fillTheJournal() {
        journal = LedgerJournal.open(dir.resolve("ledger.journal"), POSTINGS);
        SamplePostings.many(POSTINGS, ACCOUNTS).forEach(journal::append);
    }

    @AfterEach
    void closeTheJournal() {
        journal.close();
    }

    @Test
    void theBalanceSheetAddsUpEveryPosting() {
        BalanceSheet sheet = new BalanceSheet(ACCOUNTS);

        int replayed = journal.replay(sheet);

        long expected = journal.readAll().stream()
                .filter(posting -> posting.accountId() == 1L)
                .mapToLong(Posting::signedAmount)
                .sum();
        assertThat(replayed).isEqualTo(POSTINGS);
        assertThat(sheet.accounts()).isEqualTo(ACCOUNTS);
        assertThat(sheet.balance(1L)).isEqualTo(expected);
        assertThat(sheet.balance(999L)).isZero();  // an unknown account
    }

    @Test
    void aPrimitiveMapCannotStoreItsOwnMissingValue() {
        Long2LongHashMap zeroMeansMissing = new Long2LongHashMap(0L);

        // a balance that comes back to exactly zero would fail here, which is why BalanceSheet uses Long.MIN_VALUE
        assertThatThrownBy(() -> zeroMeansMissing.put(1L, 0L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("cannot accept missingValue");
    }

    @Test
    void replayingIntoABalanceSheetAllocatesNothing() {
        BalanceSheet sheet = new BalanceSheet(ACCOUNTS);
        journal.replay(sheet);  // warm-up: loads classes and creates every account entry

        long allocated = Allocations.bytesAllocatedBy(() -> journal.replay(sheet), 10);

        assertThat(sheet.postingsApplied()).isEqualTo(51L * POSTINGS);  // the warm-up, then 5 rounds of 10
        assertThat(allocated).isZero();
    }

    @Test
    void aReusedCodecEncodesWithoutAllocating() {
        PostingCodec codec = new PostingCodec();
        UnsafeBuffer buffer = new UnsafeBuffer(new byte[PostingCodec.ENCODED_LENGTH]);
        Posting salary = SamplePostings.salary();
        codec.encode(salary, buffer, 0);

        long allocated = Allocations.bytesAllocatedBy(() -> codec.encode(salary, buffer, 0), 10_000);

        assertThat(allocated).isZero();
    }

    @Test
    void decodingIntoObjectsAllocatesForEveryPosting() {
        journal.readAll();  // warm-up

        long allocated = Allocations.bytesAllocatedBy(() -> journal.readAll(), 1);

        // at least one Posting (a header and five fields) per message
        assertThat(allocated).isGreaterThan(POSTINGS * 32L);
    }

    @Test
    void boxedMapsAllocateWherePrimitiveMapsDoNot() {
        Map<Long, Long> boxed = new HashMap<>();
        List<Posting> postings = journal.readAll();
        Runnable addUp = () -> {
            for (Posting posting : postings) {
                boxed.merge(posting.accountId(), posting.signedAmount(), Long::sum);
            }
        };
        addUp.run();  // warm-up

        long allocated = Allocations.bytesAllocatedBy(addUp, 1);

        assertThat(allocated).isPositive();  // a new Long for most results
    }
}
