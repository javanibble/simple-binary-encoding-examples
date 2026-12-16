# Module 5: Variable-Length Data

This module covers the one part of an SBE message that has no fixed size: variable-length data. Each var data field is a length followed by that many bytes, placed after the block and the groups. You learn to write and read text in different encodings, the five ways to read a field from convenient to copy-free, how binary data differs from text, and how var data inside groups works.

## Table of Contents

- [Module 5: Variable-Length Data](#module-5-variable-length-data)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Signed Audit Events](#the-domain-signed-audit-events)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Variable-Length Strings](#section-1-variable-length-strings)
    - [Section 2: Ways to Read Var Data](#section-2-ways-to-read-var-data)
    - [Section 3: Binary Data](#section-3-binary-data)
    - [Section 4: Var Data in Groups](#section-4-var-data-in-groups)

## The Domain: Signed Audit Events

The schema [`audit-event.xml`](src/main/resources/sbe/audit-event.xml) (schema id 105) declares `AuditEvent`: a 17-byte block (event id, time, outcome), an `attributes` group whose elements are just a key and a value, and three var data fields. `actor` is ASCII with a one-byte length (up to 254 bytes), `action` is UTF-8 with a four-byte length, and `signature` is raw bytes with a two-byte length.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating an `AuditEvent` | The actor and every attribute key must be 1 to 254 ASCII characters, and the action must not be blank | Throws `IllegalArgumentException` |
| `AuditEventCodec.encode` | Signs every byte written so far, header included, with HMAC-SHA256, and appends the 32-byte signature | Not applicable |
| `AuditEventCodec.decode` | Recomputes the signature over the same bytes and compares it | Throws `TamperedEventException` |

### Production classes

| Class | Purpose |
| --- | --- |
| [`AuditEvent`](src/main/java/com/javanibble/audit/AuditEvent.java) | The event: who, what, when, the result and ordered attributes |
| [`Result`](src/main/java/com/javanibble/audit/Result.java) | `SUCCESS`, `DENIED` or `ERROR`, mapped to the generated `Outcome` |
| [`AuditSigner`](src/main/java/com/javanibble/audit/AuditSigner.java) | Signs and verifies a range of a buffer with HMAC-SHA256 |
| [`AuditEventCodec`](src/main/java/com/javanibble/audit/AuditEventCodec.java) | Writes the group and var data in order, then signs; reads in the same order, then verifies |
| [`TamperedEventException`](src/main/java/com/javanibble/audit/TamperedEventException.java) | Reports the event whose signature didn't match |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleEvents`](src/test/java/com/javanibble/module_05/support/SampleEvents.java) | `paymentApproved()` with UTF-8 text and two attributes, `loginDenied()` with none, a test key, `signer()`, `codec()` and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-05` | 26 tests pass |
| Run one class | `mvn test -pl module-05 -Dtest=VarDataAccessFormsTest` | 7 tests pass |
| Run one method | `mvn test -pl module-05 -Dtest=VarStringsTest#readingOutOfOrderReturnsTheWrongField` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_05`](src/test/java/com/javanibble/module_05).

### Section 1: Variable-Length Strings

#### What You Will Learn

[`VarStringsTest`](src/test/java/com/javanibble/module_05/section_01/VarStringsTest.java) writes and reads `actor` and `action`. It builds on the positional groups from Module 4.3. You'll learn:

* Var data comes after the groups and is read in schema order. Even an empty `attributes` group has to be read before `actor` and `action` (lines 40-47).
* The length comes first. `actor` is a one-byte length, 9, followed by the nine ASCII bytes; `action` uses a four-byte length because its type uses a `uint32` (lines 55-59).
* A UTF-8 length counts bytes, not characters. "café" makes the 34-character action 35 bytes long (lines 64-74).
* Reading out of order reads the wrong field. `action()` called before `actor()` takes actor's bytes as a four-byte length of 1,702,065,417 and fails with an `IndexOutOfBoundsException` (lines 79-89). With a smaller number it would have returned garbage instead.
* Empty and `null` are the same on the wire: a length of 0, read back as an empty string (lines 94-101).
* Var data grows the message, never the block. The block stays 17 bytes, so fixed fields keep their offsets (lines 106-111).
* The domain codec reads in write order. [`AuditEventCodec`](src/main/java/com/javanibble/audit/AuditEventCodec.java) writes the group, then `actor` and `action` (lines 51-54), and reads them back in the same order (lines 73-77), so the round trip is exact (lines 116-120 of the test).

Overall, a var data field is a length and some bytes, found only by reading every field before it.

### Section 2: Ways to Read Var Data

#### What You Will Learn

[`VarDataAccessFormsTest`](src/test/java/com/javanibble/module_05/section_02/VarDataAccessFormsTest.java) reads the same `actor` field in every form the generated decoder offers. A `@BeforeEach` positions the decoder at `actor` by skipping the attributes (lines 33-39). You'll learn:

* `actor()` is the easy form: it returns a new `String` (line 44).
* `getActor(byte[], offset, length)` copies into your array and returns the byte count (lines 49-54).
* A short array truncates without a word. Four bytes give "user", and the decoder still moves past the whole field, so `action` is read correctly afterwards (lines 59-65).
* `getActor(MutableDirectBuffer, ...)` copies into another buffer at any offset (lines 70-74).
* `getActor(Appendable)` appends to a reused `StringBuilder` with no intermediate `String` (lines 79-83).
* `wrapActor(DirectBuffer)` copies nothing. A reusable empty `UnsafeBuffer` becomes a view over the message's own bytes (lines 88-94). Module 11.4 builds an allocation-free path on ideas like this.
* `actorLength()` peeks without moving, and `skipActor()` moves past without reading (lines 99-105).

Overall, var data can be read as a new string, copied into memory you own, or viewed in place; choose by how much you want to allocate.

### Section 3: Binary Data

#### What You Will Learn

[`BinaryDataTest`](src/test/java/com/javanibble/module_05/section_03/BinaryDataTest.java) works with `signature`, a var data type with no `characterEncoding`. It builds on Section 5.2. You'll learn:

* Without a character encoding there are no `String` methods. The encoder has `actor(String)` and `action(String)`, but `signature` only has byte methods (lines 38-43).
* Bytes survive exactly. `0x00` and `0xff` round-trip with no character conversion (lines 48-60).
* The signature costs 2 + 32 bytes: a `uint16` length and the HMAC (lines 65-71).
* A signature makes tampering visible. [`AuditEventCodec`](src/main/java/com/javanibble/audit/AuditEventCodec.java) signs everything written before the signature, header included (lines 56-58), and verifies the same range when decoding (lines 79-84). An untouched message verifies (lines 76-78 of the test).
* A changed byte is caught. Flipping the outcome from SUCCESS to DENIED still gives a valid message, but `TamperedEventException` is thrown (lines 83-89). So is a message checked with another key (lines 94-97).

Overall, binary var data carries bytes as they are, which is what you want for signatures, hashes and nested encodings.

### Section 4: Var Data in Groups

#### What You Will Learn

[`VarDataInGroupsTest`](src/test/java/com/javanibble/module_05/section_04/VarDataInGroupsTest.java) reads `attributes`, a group whose elements are only var data. It builds on Module 4.1 and Section 5.1. You'll learn:

* Inside a group element, the order is key, then value, then the next element. After the group comes the message's own var data (lines 43-48).
* An element made only of var data has an empty block. Its block length is 0 (lines 56-57).
* The length type sets a hard limit. A one-byte length allows 254 bytes, and 255 throws `IllegalStateException: length > maxValue for type: 255` (lines 65-68).
* The domain refuses first. [`AuditEvent`](src/main/java/com/javanibble/audit/AuditEvent.java) checks the same 254 limit (lines 51-58), so the message names the field (lines 73-74 of the test).
* A buffer that is too small fails partway through. The header is already written when the exception comes, leaving half a message (lines 79-83). Use an expandable buffer, or one sized for the largest message.
* Only walking gives the length. `sbeDecodedLength()` walks the whole message and puts the decoder back where it was (lines 88-93).

Overall, var data in groups follows the same rule as everywhere else: read every field in order, and size buffers for the longest message.
