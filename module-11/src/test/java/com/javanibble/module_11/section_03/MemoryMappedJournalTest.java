package com.javanibble.module_11.section_03;

import static java.nio.file.StandardOpenOption.WRITE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.nio.ByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.List;

import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.javanibble.ledger.JournalFullException;
import com.javanibble.ledger.LedgerJournal;
import com.javanibble.ledger.Posting;
import com.javanibble.ledger.sbe.LedgerPostingDecoder;
import com.javanibble.ledger.sbe.MessageHeaderDecoder;
import com.javanibble.module_11.support.SamplePostings;

/**
 * Module 11.3 lab – a memory-mapped journal: SBE encoding straight into a file's pages.
 * <ul>
 *   <li>{@code FileChannel.map} sizes the file up front; an {@code UnsafeBuffer} wraps the mapping.</li>
 *   <li>Appending is an encode at the next offset: no {@code write} call, no copy.</li>
 *   <li>A new file is zeros, so a header with template id 0 means "nothing here yet".</li>
 *   <li>Writing the body first and the header last means a torn write reads as the end of the journal.</li>
 *   <li>The file holds plain SBE messages: generated decoders read it without the journal.</li>
 * </ul>
 * {@code force()} asks the OS to flush; without it, data is safe from a process crash but not a power cut.
 */
class MemoryMappedJournalTest {

    @TempDir
    private Path dir;

    @Test
    void theFileIsSizedForItsCapacityUpFront() throws IOException {
        Path file = dir.resolve("ledger.journal");

        try (LedgerJournal journal = LedgerJournal.open(file, 100)) {
            assertThat(journal.size()).isZero();
            assertThat(Files.size(file)).isEqualTo(100L * LedgerJournal.recordLength()).isEqualTo(4100L);
        }
    }

    @Test
    void appendedPostingsReadBackInOrder() {
        try (LedgerJournal journal = LedgerJournal.open(dir.resolve("ledger.journal"), 10)) {
            int first = journal.append(SamplePostings.salary());
            int second = journal.append(SamplePostings.rent());

            assertThat(first).isZero();
            assertThat(second).isOne();
            assertThat(journal.readAll()).containsExactly(SamplePostings.salary(), SamplePostings.rent());
        }
    }

    @Test
    void postingsSurviveClosingAndReopening() {
        Path file = dir.resolve("ledger.journal");
        List<Posting> postings = SamplePostings.many(25, 4);
        try (LedgerJournal journal = LedgerJournal.open(file, 50)) {
            postings.forEach(journal::append);
        }

        try (LedgerJournal reopened = LedgerJournal.open(file, 50)) {
            assertThat(reopened.size()).isEqualTo(25);  // found by scanning for the first empty header
            assertThat(reopened.readAll()).isEqualTo(postings);
        }
    }

    @Test
    void anUnwrittenSlotHasTemplateIdZero() {
        try (LedgerJournal journal = LedgerJournal.open(dir.resolve("ledger.journal"), 10)) {
            journal.append(SamplePostings.salary());

            assertThat(journal.templateIdAt(0)).isEqualTo(1);
            assertThat(journal.templateIdAt(1)).isZero();
        }
    }

    @Test
    void aBodyWithoutAHeaderIsNotAPosting() throws IOException {
        Path file = dir.resolve("ledger.journal");
        try (LedgerJournal journal = LedgerJournal.open(file, 10)) {
            journal.append(SamplePostings.salary());
        }
        // simulate a crash after the second body was written but before its header
        byte[] body = new byte[33];
        Arrays.fill(body, (byte) 0x7F);
        try (FileChannel raw = FileChannel.open(file, WRITE)) {
            raw.write(ByteBuffer.wrap(body), LedgerJournal.recordLength() + 8L);
        }

        try (LedgerJournal reopened = LedgerJournal.open(file, 10)) {
            assertThat(reopened.size()).isOne();
        }
    }

    @Test
    void aFullJournalRejectsMoreAndKeepsWhatItHas() {
        try (LedgerJournal journal = LedgerJournal.open(dir.resolve("ledger.journal"), 2)) {
            journal.append(SamplePostings.salary());
            journal.append(SamplePostings.rent());

            assertThatThrownBy(() -> journal.append(SamplePostings.salary()))
                    .isInstanceOf(JournalFullException.class)
                    .hasMessage("Journal is full: capacity=2 postings");
            assertThat(journal.size()).isEqualTo(2);
        }
    }

    @Test
    void theFileHoldsPlainSbeMessages() throws IOException {
        Path file = dir.resolve("ledger.journal");
        try (LedgerJournal journal = LedgerJournal.open(file, 10)) {
            journal.append(SamplePostings.salary());
            journal.append(SamplePostings.rent());
        }

        UnsafeBuffer bytes = new UnsafeBuffer(Files.readAllBytes(file));
        LedgerPostingDecoder decoder = new LedgerPostingDecoder()
                .wrapAndApplyHeader(bytes, LedgerJournal.recordLength(), new MessageHeaderDecoder());

        assertThat(decoder.postingId()).isEqualTo(2L);
        assertThat(decoder.amountCents()).isEqualTo(120_000L);
    }
}
