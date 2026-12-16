# Module 11: Buffers and Performance

SBE is fast because of what it doesn't do: it doesn't copy, doesn't allocate and doesn't care where its bytes live. This module puts that to work in a small ledger. You choose the byte order in the schema, run the same codecs over heap arrays, direct buffers and NIO channels, keep postings in a memory-mapped journal file, and replay that journal into balances without allocating a single object on the hot path.

## Table of Contents

- [Module 11: Buffers and Performance](#module-11-buffers-and-performance)
  - [Table of Contents](#table-of-contents)
  - [The Domain: A Ledger Journal](#the-domain-a-ledger-journal)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Byte Order](#section-1-byte-order)
    - [Section 2: Off-Heap Buffers and NIO Channels](#section-2-off-heap-buffers-and-nio-channels)
    - [Section 3: Memory-Mapped Journal](#section-3-memory-mapped-journal)
    - [Section 4: Allocation-Free Hot Path](#section-4-allocation-free-hot-path)

## The Domain: A Ledger Journal

The schema [`ledger-posting.xml`](src/main/resources/sbe/ledger-posting.xml) (schema id 111) is `bigEndian` on purpose, so every byte-order lesson shows a difference. It declares the `EntrySide` enum, encoded as a single `char` (`D` or `C`), and one fixed-size message, `LedgerPosting`: `postingId`, `accountId`, `amountCents`, `side` and `postedAtNanos`. The block is 33 bytes, so a posting with its 8-byte header is always 41 bytes. That fixed size is what lets the journal find any posting by arithmetic alone.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating a `Posting` | `postingId` and `amountCents` must be positive, and `side` is required | Throws `IllegalArgumentException`, or `NullPointerException` for a `null` side |
| Opening a `LedgerJournal` | `capacity` must be positive; the file is mapped at `capacity * 41` bytes | Throws `IllegalArgumentException`; I/O failures become `UncheckedIOException` |
| `LedgerJournal.append` | The journal holds at most `capacity` postings | Throws `JournalFullException` ("Journal is full: capacity=N postings") and keeps what it has |
| `PostingTransport.receive` | A whole 41-byte posting must arrive | Throws `EOFException` ("Channel closed after X of 41 bytes") |
| `BalanceSheet.balance` | An account with no postings has balance 0 | Not applicable |

### Production classes

| Class | Purpose |
| --- | --- |
| [`Posting`](src/main/java/com/javanibble/ledger/Posting.java), [`Side`](src/main/java/com/javanibble/ledger/Side.java) | The domain record and its debit/credit side, with `signedAmount()` |
| [`PostingCodec`](src/main/java/com/javanibble/ledger/PostingCodec.java) | Encodes and decodes a `Posting` with reused flyweights, on any Agrona buffer |
| [`PostingTransport`](src/main/java/com/javanibble/ledger/PostingTransport.java) | Sends and receives postings over any NIO channel through one direct `ByteBuffer` |
| [`LedgerJournal`](src/main/java/com/javanibble/ledger/LedgerJournal.java) | An append-only, memory-mapped file of fixed-size SBE messages |
| [`PostingVisitor`](src/main/java/com/javanibble/ledger/PostingVisitor.java) | A callback that sees each posting as a buffer and an offset, not as an object |
| [`BalanceSheet`](src/main/java/com/javanibble/ledger/BalanceSheet.java) | A `PostingVisitor` that keeps balances in Agrona's `Long2LongHashMap` |
| [`JournalFullException`](src/main/java/com/javanibble/ledger/JournalFullException.java) | Thrown when the journal has no free slot |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SamplePostings`](src/test/java/com/javanibble/module_11/support/SamplePostings.java) | A salary credit of 250000 cents (id 1) and a rent debit of 120000 cents (id 2) on account 4001, `many(count, accounts)` and `hex(buffer, offset, length)` |
| [`Allocations`](src/test/java/com/javanibble/module_11/support/Allocations.java) | `bytesAllocatedBy(action, times)`: bytes the current thread allocated, the fewest of 5 rounds |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-11` | 30 tests pass |
| Run one class | `mvn test -pl module-11 -Dtest=ByteOrderTest` | 7 tests pass |
| Run one method | `mvn test -pl module-11 -Dtest=AllocationFreeTest#replayingIntoABalanceSheetAllocatesNothing` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_11`](src/test/java/com/javanibble/module_11).

### Section 1: Byte Order

#### What You Will Learn

[`ByteOrderTest`](src/test/java/com/javanibble/module_11/section_01/ByteOrderTest.java) looks at the bytes [`PostingCodec`](src/main/java/com/javanibble/ledger/PostingCodec.java) writes for a big-endian schema. It builds on the wire layout from Module 1.4, where every schema was little-endian. You'll learn:

* The schema picks the byte order, and the generated code bakes it in. The `byteOrder="bigEndian"` attribute turns into a `BYTE_ORDER` constant on every codec, the header codecs included (lines 35-37).
* Big-endian puts the most significant byte first. `postingId` 1 is written as `00 00 00 00 00 00 00 01` (line 45), the reverse of what you saw in Module 1.
* The message header follows the schema's byte order too. `blockLength` 33, `templateId` 1, `schemaId` 111 and `version` 0 read `00 21 00 01 00 6f 00 00` (line 53). A reader that assumes a little-endian header would see a block length of 8448.
* Reading with the wrong order fails silently. An Agrona `getLong` without a `ByteOrder` uses the CPU's native order, little-endian on x86-64 and ARM64, so it returns `Long.reverseBytes(250_000L)` instead of throwing (lines 60-65).
* A JDK `ByteBuffer` is big-endian until you call `order(...)`, so it reads this schema correctly by default and the wrong value once switched to little-endian (lines 69-75). Agrona's buffers have no such state, which Section 2 shows.
* A single byte has no byte order. The `char` enum reads `'C'` whatever order you assume (line 83), and the codecs swap every wider field back, so a round trip is exact (line 90).

Overall, byte order is a property of the schema, not the buffer: both ends must agree on it, and nothing on the wire tells a reader that it guessed wrong.

### Section 2: Off-Heap Buffers and NIO Channels

#### What You Will Learn

[`OffHeapBuffersTest`](src/test/java/com/javanibble/module_11/section_02/OffHeapBuffersTest.java) runs one `PostingCodec` over the different kinds of Agrona buffer. It builds on the flyweights and buffers from Module 1.2. You'll learn:

* The same codec works on heap and off-heap memory. `UnsafeBuffer` wraps a `byte[]` or a direct `ByteBuffer` behind the same interface; the direct one has no `byteArray()` and decodes to the same posting (lines 32-42).
* An `UnsafeBuffer` writes into the `ByteBuffer`'s memory but never moves its `position` or `limit` (lines 46-55). The JDK sees `postingId` at offset 8 (line 52), but before a channel write you have to set the limit to the encoded length yourself, as `PostingTransport` does.
* A wrapping constructor gives you a window into a bigger buffer. `new UnsafeBuffer(whole, 41, 41)` lets a codec write at offset 0 of the second slot (lines 59-67), with no copy.
* A fixed buffer that is too small throws `IndexOutOfBoundsException` at the first field that doesn't fit: "Range [16, 16 + 8) out of bounds for length 16" is `accountId`, the second field (lines 71-76). The header and `postingId` are already written by then.
* `ExpandableDirectByteBuffer` grows to fit instead of throwing (lines 80-86). It suits encoding into scratch space; a mapped file or socket frame needs a fixed size.
* The `ByteBuffer`'s own `order()` is ignored. The generated code passes `BIG_ENDIAN` on every call, so a little-endian `ByteBuffer` still holds big-endian bytes, which the JDK then reads reversed (lines 90-98).

[`ChannelTransportTest`](src/test/java/com/javanibble/module_11/section_02/ChannelTransportTest.java) moves postings through NIO channels with [`PostingTransport`](src/main/java/com/javanibble/ledger/PostingTransport.java), which keeps one direct `ByteBuffer` and one `UnsafeBuffer` over the same memory (lines 22-23 of `PostingTransport`). You'll learn:

* SBE bytes go straight from the encoder to the channel. `send` encodes, sets `frame.clear().limit(length)` and writes until nothing remains (lines 27-33 of `PostingTransport`), so a posting crosses a `Pipe` unchanged (lines 39-46).
* One transport object can send or receive any number of postings, because the frame is reused. Twenty postings arrive in the order they were sent (lines 50-64).
* A file is just another channel. Two postings written to a `FileChannel` make an 82-byte file and read back in order (lines 68-83).
* Channel reads can be short, so `receive` loops until the 41-byte frame is full (lines 37-45 of `PostingTransport`). If the channel closes first, it throws `EOFException` with "Channel closed after 10 of 41 bytes" (lines 87-94), rather than decoding half a posting.

Overall, Agrona buffers let the same codec work over heap, direct and channel memory, but you manage the `ByteBuffer` position, limit and size yourself.

### Section 3: Memory-Mapped Journal

#### What You Will Learn

[`MemoryMappedJournalTest`](src/test/java/com/javanibble/module_11/section_03/MemoryMappedJournalTest.java) drives [`LedgerJournal`](src/main/java/com/javanibble/ledger/LedgerJournal.java), a file mapped into memory with `FileChannel.map` (line 64 of `LedgerJournal`) and wrapped in an `UnsafeBuffer`. It builds on the off-heap buffers from Section 2. You'll learn:

* A mapped file is sized up front. Opening a journal for 100 postings creates a 4100-byte file before anything is written (lines 43-49), and `recordLength()` is the fixed 41 bytes (line 72 of `LedgerJournal`).
* Fixed-size messages make the file an array. Posting `i` lives at `i * 41`, so `append` returns its index and `readAll` decodes in order (lines 53-61) with no index file.
* The file is its own index. On open, the journal scans for the first slot whose header `templateId` is 0 (line 51 of `LedgerJournal`), so 25 postings are found again after closing and reopening (lines 65-75).
* An unwritten slot is all zeros, and template id 0 means "empty" (lines 79-85). This works because the schema never uses 0 as a template id.
* Write order makes a crash safe. `append` writes the body first (lines 91-96 of `LedgerJournal`) and the header last, with the template id (lines 97-101), so a body without a header is not counted (lines 89-103). A real journal would also need memory ordering and `force()` (line 137 of `LedgerJournal`) between the two steps.
* A full journal throws `JournalFullException` and keeps the postings it has (lines 107-116).
* The file holds plain SBE messages. A generated decoder reads the second posting straight from `Files.readAllBytes` at offset 41 (lines 120-132), so other tools can read the journal without `LedgerJournal`.
* Closing a journal forces the data to disk and unmaps the file with Agrona's `IoUtil.unmap` (lines 141-147 of `LedgerJournal`), so it doesn't wait for the garbage collector to release the mapping.

Overall, fixed-size SBE messages in a mapped file give you a persistent, indexed log without serialization or an index file, as long as you write the header last.

### Section 4: Allocation-Free Hot Path

#### What You Will Learn

[`AllocationFreeTest`](src/test/java/com/javanibble/module_11/section_04/AllocationFreeTest.java) replays a journal of 1000 postings over 10 accounts into a [`BalanceSheet`](src/main/java/com/javanibble/ledger/BalanceSheet.java) and measures allocation with [`Allocations`](src/test/java/com/javanibble/module_11/support/Allocations.java). It builds on the journal from Section 3 and the reused flyweights from Module 8. You'll learn:

* A visitor sees a buffer and an offset, not an object. `replay` hands each slot to `onPosting` (lines 121-126 of `LedgerJournal`), and `BalanceSheet` reads it with a reused decoder (lines 33-39 of `BalanceSheet`). The balances match the ones computed from `Posting` objects (lines 57-69).
* Primitive maps avoid boxing, but they need a "missing" value. `Long2LongHashMap.get` returns that value for an unknown key, and the map refuses to store it: with 0 as the missing value, a balance that comes back to exactly 0 throws "cannot accept missingValue" (lines 73-79). `BalanceSheet` uses `Long.MIN_VALUE` instead (line 20 of `BalanceSheet`) and maps it back to 0 in `balance` (lines 43-45).
* After a warm-up, replaying into the balance sheet allocates nothing (lines 83-90). The warm-up loads classes and creates every map entry; then 50 more replays of 1000 postings each allocate 0 bytes.
* Measuring allocation is noisy. `Allocations` reads `ThreadMXBean.getCurrentThreadAllocatedBytes` and keeps the fewest bytes of 5 rounds (lines 23-32 of `Allocations`), because the JIT can allocate during the first round.
* A reused `PostingCodec` encodes 10000 times without allocating (lines 94-102), because its flyweights and the buffer are created once.
* Decoding into objects allocates for every message. `readAll` builds a `Posting` per slot, at least 32 bytes each (lines 106-112), and a boxed `HashMap<Long, Long>` allocates where the primitive map didn't (lines 116-128).

Overall, SBE's zero-allocation promise holds only if your own code keeps it: reuse flyweights and buffers, read fields where they lie, and keep results in primitive collections.
