# Module 1: Foundations

This module takes you from an XML schema to bytes and back. You generate your first codecs, encode and decode one fixed-size message, see why SBE codecs are flyweights over a buffer, read the 8-byte message header, and find every byte of a message on the wire. The last section is a set of tests that fail on purpose, so you can learn to read SBE's failure messages.

## Table of Contents

- [Module 1: Foundations](#module-1-foundations)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Account Balances](#the-domain-account-balances)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Your First Message](#section-1-your-first-message)
    - [Section 2: Flyweights and Buffers](#section-2-flyweights-and-buffers)
    - [Section 3: The Message Header](#section-3-the-message-header)
    - [Section 4: Wire Layout](#section-4-wire-layout)
    - [Section 5: Reading SBE Failures](#section-5-reading-sbe-failures)

## The Domain: Account Balances

The schema [`account-balance.xml`](src/main/resources/sbe/account-balance.xml) (schema id 101, version 0) declares one message, `AccountBalance`, made only of 8-byte integers: `accountId` (`uint64`), `balanceCents`, `overdraftLimitCents` and `asOfEpochMillis` (all `int64`). SbeTool turns it into `AccountBalanceEncoder`, `AccountBalanceDecoder`, `MessageHeaderEncoder` and `MessageHeaderDecoder` in `com.javanibble.accounts.sbe` during `generate-sources`.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating an `AccountBalance` | `accountId` must be positive, the overdraft limit must not be negative, and `asOf` is required | Throws `IllegalArgumentException`, or `NullPointerException` for a `null` `asOf` |
| `asOf` | Kept to the millisecond, because that is all the wire carries | Not applicable |
| `BalanceCodec.encode` | Writes the header and the 32-byte body: 40 bytes in all | An `IndexOutOfBoundsException` from Agrona if the buffer is too small |
| `BalanceCodec.decode` | The header must name schema 101 and template 1 | Throws `UnexpectedMessageException` |

### Production classes

| Class | Purpose |
| --- | --- |
| [`AccountBalance`](src/main/java/com/javanibble/accounts/AccountBalance.java) | The balance of one account at one moment, with `availableCents()` and `isOverdrawn()` |
| [`BalanceCodec`](src/main/java/com/javanibble/accounts/BalanceCodec.java) | Encodes and decodes an `AccountBalance` with reused generated flyweights, and checks the header |
| [`UnexpectedMessageException`](src/main/java/com/javanibble/accounts/UnexpectedMessageException.java) | Reports the schema id and template id that were found instead |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`Buffers`](src/test/java/com/javanibble/module_01/support/Buffers.java) | `newBuffer()` for a 128-byte `UnsafeBuffer`, `sampleBalance()` for account 1001, and `hex(...)` to show bytes as text |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-01` | 23 tests pass. The failure demo is excluded |
| Run one class | `mvn test -pl module-01 -Dtest=WireLayoutTest` | 6 tests pass |
| Run one method | `mvn test -pl module-01 -Dtest=MessageHeaderTest#theDecoderChecksTheTemplateId` | 1 test passes |
| Run the failure demo | `mvn test -pl module-01 -Dtest=SbeFailuresDemoTest -DexcludedGroups=none` | `BUILD FAILURE`, as intended: 4 tests, 1 failure and 3 errors |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_01`](src/test/java/com/javanibble/module_01).

### Section 1: Your First Message

#### What You Will Learn

[`FirstMessageTest`](src/test/java/com/javanibble/module_01/section_01/FirstMessageTest.java) encodes an `AccountBalance` with the generated encoder and reads it back with the generated decoder. You'll learn:

* SBE code is generated from a schema. `AccountBalanceEncoder` and `AccountBalanceDecoder` don't exist in `src/main/java`; SbeTool writes them from `account-balance.xml` before compilation, and the test uses them like any other class (lines 31-39).
* Encoding is a chain of setters on a wrapped buffer. `wrapAndApplyHeader` points the encoder at offset 0 and writes the header first, then each setter writes one field (lines 31-36).
* Fixed-size fields can be written and read in any order. `fieldsCanBeReadInAnyOrder` writes `asOfEpochMillis` before `balanceCents` and reads `balanceCents` first (lines 49-60). A field you never write reads as zero, because a new `byte[]` is all zeros (line 61). Module 4 shows where order does matter.
* A domain codec hides the generated code. [`BalanceCodec`](src/main/java/com/javanibble/accounts/BalanceCodec.java) maps a record to the flyweights and back. It writes 40 bytes, and the decoded record equals the original (lines 69-73).
* `int64` is signed, `uint64` is not. A negative balance survives the trip (line 85), while `accountId`, a `uint64`, is still a Java `long`. Module 2.1 covers how unsigned types map to Java.
* The generated classes carry the schema's facts as constants. `SCHEMA_ID`, `SCHEMA_VERSION`, `TEMPLATE_ID` and `BLOCK_LENGTH` (4 fields of 8 bytes = 32) come straight from the XML (lines 91-94).

Overall, SBE turns a schema into small classes that write fields straight into a buffer and read them straight back, with no object model in between.

### Section 2: Flyweights and Buffers

#### What You Will Learn

[`FlyweightsTest`](src/test/java/com/javanibble/module_01/section_02/FlyweightsTest.java) shows that encoders and decoders hold no data of their own: they are views over a buffer. It builds on the round trip from Section 1.1. You'll learn:

* One codec object serves many messages. The same encoder is re-wrapped at offset 40 for a second message, and the same decoder reads both (lines 38-47). Nothing is allocated per message.
* A flyweight reads the buffer when you call the getter, not when you wrap. After the decoder is wrapped, the encoder writes `999` again, and the decoder sees the new value (lines 57-60).
* `UnsafeBuffer` wraps your own memory. The encoder writes into the `byte[]` you passed in, lowest byte first because the schema is little-endian (lines 68-74).
* The same codec works on memory outside the Java heap. A direct `ByteBuffer` has no array behind it, so `byteArray()` is `null`, yet the round trip is identical (lines 79-85). Module 11.2 goes further with off-heap buffers.
* Buffers either grow or refuse. `ExpandableArrayBuffer` grows from 8 bytes to fit a message written at offset 100 (lines 90-97), while a fixed 16-byte `UnsafeBuffer` throws `IndexOutOfBoundsException` from Agrona's bounds check (lines 102-107).

Overall, an SBE codec is a cursor over bytes you own. Reuse it, and choose a buffer that is big enough or that can grow.

### Section 3: The Message Header

#### What You Will Learn

[`MessageHeaderTest`](src/test/java/com/javanibble/module_01/section_03/MessageHeaderTest.java) reads the 8-byte header that `wrapAndApplyHeader` writes in front of every message. It builds on the encoders from Section 1.1. You'll learn:

* The header says what follows. `blockLength` (32), `templateId` (1), `schemaId` (101) and `version` (0) all match the encoder's constants, and the header itself is 8 bytes (lines 34-40).
* Plain `wrap` writes no header. The first 8 bytes are then the `accountId`, and a header decoder reads them as a `blockLength` of 1001 without complaint (lines 45-52).
* Without a header the caller supplies the block length and version. The decoder's four-argument `wrap` takes them explicitly (lines 60-63).
* The generated decoder checks the template id. A header that says template 99 makes `wrapAndApplyHeader` throw `IllegalStateException: Invalid TEMPLATE_ID: 99` (lines 68-72).
* It doesn't check the schema id. A message stamped with schema 999 decodes as if nothing were wrong (lines 77-82).
* So the domain codec checks both. `BalanceCodec.decode` compares the schema id and the template id (lines 56-58 of `BalanceCodec`) and throws `UnexpectedMessageException` carrying both ids (lines 91-95).

Overall, the header is how a reader knows what it is looking at, but only the template id is checked for you; check the schema id yourself.

### Section 4: Wire Layout

#### What You Will Learn

[`WireLayoutTest`](src/test/java/com/javanibble/module_01/section_04/WireLayoutTest.java) finds every byte of an encoded `AccountBalance`, building on the header from Section 1.3. You'll learn:

* Every fixed field has a fixed offset. The generated `...EncodingOffset()` methods give 0, 8, 16 and 24, and each field is 8 bytes long (lines 32-36).
* The header is four little-endian `uint16` values. In hex it reads `20 00 01 00 65 00 00 00`: 32, 1, 101 and 0 (line 44).
* A generated getter is just a read at an offset. Reading 8 bytes at header + 8 with `getLong` gives the balance, 25000, stored as `a8 61 00 ...` (lines 51-55).
* The wrong byte order reads nonsense. Reading the same 8 bytes big-endian gives `0xa861000000000000` instead of 25000 (lines 62-64). Module 11.1 uses a big-endian schema.
* The wrong offset isn't detected. A decoder wrapped 8 bytes too early returns the `accountId` as the balance (lines 72-76). Nothing in the bytes says where a message starts.
* Binary is small. The same balance as JSON is 99 bytes and must be parsed; in SBE it is 40 bytes and can be read in place (lines 81-87).

Overall, an SBE message is a fixed map of offsets; knowing that map lets you read any field directly, and getting it wrong fails silently.

### Section 5: Reading SBE Failures

#### What You Will Learn

[`SbeFailuresDemoTest`](src/test/java/com/javanibble/module_01/section_05/SbeFailuresDemoTest.java) is tagged `expected-failure-tests`, so the normal build skips it. Every test fails on purpose, so you can read each failure message. It repeats the traps from Sections 1.2 to 1.4. You'll learn:

* A buffer that is too small fails inside Agrona. The message `Range [16, 16 + 8) out of bounds for length 16` names the write that didn't fit (lines 33-36).
* A wrong template id fails in the generated decoder, with `Invalid TEMPLATE_ID: 7` (lines 41-44).
* A foreign schema id is caught only by the domain codec, whose `UnexpectedMessageException` names both ids (lines 49-54).
* Decoding from the wrong offset throws nothing. Only the test's own assertion notices that `accountId` came back as 256256 instead of 1001 (lines 59-64).

Overall, SBE fails loudly only on bounds and template ids; everything else needs a check of your own or a test.
