package com.javanibble.ledger;

import static java.nio.file.StandardOpenOption.CREATE;
import static java.nio.file.StandardOpenOption.READ;
import static java.nio.file.StandardOpenOption.WRITE;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.MappedByteBuffer;
import java.nio.channels.FileChannel;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import org.agrona.IoUtil;
import org.agrona.concurrent.UnsafeBuffer;

import com.javanibble.ledger.sbe.LedgerPostingEncoder;
import com.javanibble.ledger.sbe.MessageHeaderDecoder;
import com.javanibble.ledger.sbe.MessageHeaderEncoder;

/**
 * An append-only journal of postings in a memory-mapped file: SBE messages written straight into the page cache.
 * <p>
 * The file is mapped once at its full size and wrapped in an {@link UnsafeBuffer}, so appending is an SBE encode at
 * the next offset with no system call (Module 11.3). A new file is all zeros, so a header with template id 0 marks
 * the end; each posting's body is written before its header, so a half-written posting still reads as the end.
 * Reopening a file finds the end by scanning for that first empty header.
 */
public final class LedgerJournal implements AutoCloseable {

    private static final int RECORD_LENGTH = PostingCodec.ENCODED_LENGTH;
    private static final int TEMPLATE_ID_OFFSET = 2;

    private final FileChannel channel;
    private final MappedByteBuffer mapped;
    private final UnsafeBuffer buffer;
    private final int capacity;
    private final PostingCodec codec = new PostingCodec();
    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final LedgerPostingEncoder encoder = new LedgerPostingEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private int size;

    private LedgerJournal(FileChannel channel, MappedByteBuffer mapped, int capacity) {
        this.channel = channel;
        this.mapped = mapped;
        this.buffer = new UnsafeBuffer(mapped);
        this.capacity = capacity;
        while (size < capacity && buffer.getShort(offsetOf(size) + TEMPLATE_ID_OFFSET) != 0) {
            size++;
        }
    }

    /** Opens the journal, creating and sizing the file for {@code capacity} postings if it is new. */
    public static LedgerJournal open(Path file, int capacity) {
        Objects.requireNonNull(file, "file");
        if (capacity <= 0) {
            throw new IllegalArgumentException("capacity must be positive: " + capacity);
        }
        try {
            FileChannel channel = FileChannel.open(file, CREATE, READ, WRITE);
            MappedByteBuffer mapped = channel.map(FileChannel.MapMode.READ_WRITE, 0, (long) capacity * RECORD_LENGTH);
            return new LedgerJournal(channel, mapped, capacity);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** The bytes one posting takes in the file. */
    public static int recordLength() {
        return RECORD_LENGTH;
    }

    public int size() {
        return size;
    }

    public int capacity() {
        return capacity;
    }

    /** Appends a posting and returns its index. The body goes in first and the header last. */
    public int append(Posting posting) {
        Objects.requireNonNull(posting, "posting");
        if (size == capacity) {
            throw new JournalFullException(capacity);
        }
        int offset = offsetOf(size);
        encoder.wrap(buffer, offset + MessageHeaderEncoder.ENCODED_LENGTH)
                .postingId(posting.postingId())
                .accountId(posting.accountId())
                .amountCents(posting.amountCents())
                .side(PostingCodec.toWire(posting.side()))
                .postedAtNanos(posting.postedAtNanos());
        headerEncoder.wrap(buffer, offset)
                .blockLength(LedgerPostingEncoder.BLOCK_LENGTH)
                .schemaId(LedgerPostingEncoder.SCHEMA_ID)
                .version(LedgerPostingEncoder.SCHEMA_VERSION)
                .templateId(LedgerPostingEncoder.TEMPLATE_ID);  // the template id marks the slot as written
        return size++;
    }

    /** The posting at an index, decoded into a new object. */
    public Posting get(int index) {
        Objects.checkIndex(index, size);
        return codec.decode(buffer, offsetOf(index));
    }

    /** Every posting, in order, as new objects: easy, but it allocates. */
    public List<Posting> readAll() {
        List<Posting> postings = new ArrayList<>(size);
        for (int i = 0; i < size; i++) {
            postings.add(get(i));
        }
        return postings;
    }

    /** Hands every posting to the visitor where it lies in the file, allocating nothing. Returns the count. */
    public int replay(PostingVisitor visitor) {
        Objects.requireNonNull(visitor, "visitor");
        for (int i = 0; i < size; i++) {
            visitor.onPosting(buffer, offsetOf(i));
        }
        return size;
    }

    /** The template id in the header at an index: 0 for a slot nothing has been written to. */
    public int templateIdAt(int index) {
        Objects.checkIndex(index, capacity);
        return headerDecoder.wrap(buffer, offsetOf(index)).templateId();
    }

    /** Asks the operating system to write the mapped pages to disk. */
    public void force() {
        mapped.force();
    }

    @Override
    public void close() {
        force();
        IoUtil.unmap(mapped);
        try {
            channel.close();
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    private static int offsetOf(int index) {
        return index * RECORD_LENGTH;
    }
}
