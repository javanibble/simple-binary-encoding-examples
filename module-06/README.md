# Module 6: Multiple Messages and Framing

This module puts several message types in one schema and shows how a reader tells them apart. The header's template id picks the decoder, a sealed interface makes the domain side exhaustive, a length prefix turns many messages into a stream that can be walked and skipped, and the generated `toString` and `appendTo` make any message loggable.

## Table of Contents

- [Module 6: Multiple Messages and Framing](#module-6-multiple-messages-and-framing)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Identity Events](#the-domain-identity-events)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Many Messages, One Schema](#section-1-many-messages-one-schema)
    - [Section 2: Dispatching on the Header](#section-2-dispatching-on-the-header)
    - [Section 3: Streams of Messages](#section-3-streams-of-messages)
    - [Section 4: Logging Messages](#section-4-logging-messages)

## The Domain: Identity Events

The schema [`identity-events.xml`](src/main/resources/sbe/identity-events.xml) (schema id 106) declares four messages that an identity service emits: `LoginSucceeded` (template 1), `LoginFailed` (2), `TokenIssued` (3) and `SessionEnded` (4). They share the header and the types, and each has its own block. Encoded, the sample session is 22, 37, 38 and 24 bytes.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Usernames | 1 to 254 ASCII characters | Throws `IllegalArgumentException` |
| `TokenIssued` | Expires after a positive whole number of seconds, has at least one scope and a non-blank token id | Throws `IllegalArgumentException` |
| `IdentityEventCodec.decode` | The header must name schema 106 and a known template | Throws `UnknownMessageException` |
| `EventLog.readAll` | Each frame starts with a 4-byte little-endian length | Unknown messages are counted as skipped, not thrown |

### Production classes

| Class | Purpose |
| --- | --- |
| [`IdentityEvent`](src/main/java/com/javanibble/identity/IdentityEvent.java) | A sealed interface over the four event records |
| [`LoginSucceeded`](src/main/java/com/javanibble/identity/LoginSucceeded.java), [`LoginFailed`](src/main/java/com/javanibble/identity/LoginFailed.java), [`TokenIssued`](src/main/java/com/javanibble/identity/TokenIssued.java), [`SessionEnded`](src/main/java/com/javanibble/identity/SessionEnded.java) | One record per message |
| [`Usernames`](src/main/java/com/javanibble/identity/Usernames.java) | The shared username rule |
| [`IdentityEventCodec`](src/main/java/com/javanibble/identity/IdentityEventCodec.java) | Encodes any event with a pattern-matching `switch`, and decodes by template id |
| [`UnknownMessageException`](src/main/java/com/javanibble/identity/UnknownMessageException.java) | Reports the schema id and template id it didn't recognise |
| [`EventLog`](src/main/java/com/javanibble/identity/EventLog.java) | An in-memory log of length-prefixed frames that can be read back and skips unknown messages |
| [`EventFormatter`](src/main/java/com/javanibble/identity/EventFormatter.java) | Turns any message into one log line with a reused `StringBuilder` |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleIdentityEvents`](src/test/java/com/javanibble/module_06/support/SampleIdentityEvents.java) | One event of each type, `session()` with all four in order, and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-06` | 24 tests pass |
| Run one class | `mvn test -pl module-06 -Dtest=StreamsOfMessagesTest` | 5 tests pass |
| Run one method | `mvn test -pl module-06 -Dtest=DispatchingTest#theGeneratedDecoderChecksOnlyTheTemplateId` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_06`](src/test/java/com/javanibble/module_06).

### Section 1: Many Messages, One Schema

#### What You Will Learn

[`ManyMessagesOneSchemaTest`](src/test/java/com/javanibble/module_06/section_01/ManyMessagesOneSchemaTest.java) compares the four messages of the identity schema. It builds on the header from Module 1.3. You'll learn:

* Each message has its own template id, from 1 to 4 (lines 34-37).
* They all share the schema id, 106, and so does the header (lines 42-45).
* Field ids belong to their message. `LoginSucceeded.userId` and `SessionEnded.sessionId` both have id 1 (lines 51-52).
* Each message has its own block: 9, 16 and 21 bytes for three of them (lines 57-59).
* One header encoder serves every message type. The same flyweight writes template 1 at offset 0 and template 4 at offset 100 (lines 64-70).
* A sealed type matches the schema. [`IdentityEventCodec`](src/main/java/com/javanibble/identity/IdentityEventCodec.java) encodes with a `switch` over the sealed `IdentityEvent` (lines 55-82), and every event in the session round-trips (lines 77-80 of the test).

Overall, one schema can carry a whole family of messages; they share types and a header, and the template id names each one.

### Section 2: Dispatching on the Header

#### What You Will Learn

[`DispatchingTest`](src/test/java/com/javanibble/module_06/section_02/DispatchingTest.java) reads the header first and then picks the decoder. It builds on Section 6.1. You'll learn:

* The header says what follows: template 3 with a block of 21 bytes is a `TokenIssued` (lines 40-43).
* Decoding returns the right type. [`IdentityEventCodec.decode`](src/main/java/com/javanibble/identity/IdentityEventCodec.java) switches on the template id (lines 96-116), so a `LoginFailed` and a `SessionEnded` come back as their own records (lines 48-52 of the test).
* A sealed interface makes dispatch exhaustive. The `switch` in the test needs no `default`, and the compiler complains if a fifth event is added (lines 60-67).
* An unknown template is refused with `UnknownMessageException: Unknown message: schemaId=106, templateId=5` (lines 72-76).
* So is another schema, even with a template id we know. The codec checks the schema id first (lines 92-94 of the codec), and the exception carries both ids (lines 81-87).
* The generated decoder checks only the template id. Without the codec, a message from schema 105 decodes as if it were ours (lines 92-97).

Overall, dispatch is a `switch` on the header: check the schema id yourself, then let the template id choose the decoder.

### Section 3: Streams of Messages

#### What You Will Learn

[`StreamsOfMessagesTest`](src/test/java/com/javanibble/module_06/section_03/StreamsOfMessagesTest.java) puts many messages into one buffer, with and without framing. It builds on Section 6.2. You'll learn:

* Messages can be written back to back. Each starts where the previous one ended, 121 bytes for the whole session (lines 38-43).
* An unframed stream can only be walked by decoding every message. To find the second message, the first must be decoded completely, var data included, with `sbeDecodedLength()` (lines 48-57).
* A length prefix makes a frame. [`EventLog`](src/main/java/com/javanibble/identity/EventLog.java) writes a 4-byte little-endian length before each message (lines 77-82), so the message starts at offset 4 (lines 62-68 of the test).
* Frames are read back in order. Four events give four frames of 4 bytes plus the 121 bytes of messages (lines 73-81).
* The frame length, not the decoder, moves the reader on. `readAll` advances by the frame length (line 57 of `EventLog`), so a message it doesn't know is skipped and the next one is still found (lines 86-99 of the test).

Overall, SBE defines messages, not streams; add a length prefix so a reader can find, skip and survive the messages it doesn't understand.

### Section 4: Logging Messages

#### What You Will Learn

[`LoggingTest`](src/test/java/com/javanibble/module_06/section_04/LoggingTest.java) prints messages with the generated `toString` and `appendTo`. It builds on the dispatch from Section 6.2. You'll learn:

* A decoder prints itself. The line shows the template, schema, version and block length, then each field, with var data in quotes (lines 36-40).
* Printing doesn't move the decoder. `toString()` reads the username internally, yet `username()` still works afterwards (lines 46-50).
* An encoder prints what it has written so far; an unset field shows 0 (lines 55-59).
* Sets and enums print by name: `scopes={accountsRead,paymentsWrite}` and `reason=BAD_PASSWORD` (lines 64-70).
* `appendTo` writes into a `StringBuilder` you reuse (lines 75-82). [`EventFormatter`](src/main/java/com/javanibble/identity/EventFormatter.java) clears one builder per call (line 31) and appends whichever decoder the template id picks (lines 38-44).
* A formatter for logs must handle anything. Unknown templates and foreign schemas become a short marker instead of an exception (lines 87-94).
* The header prints too: `(blockLength=16|templateId=4|schemaId=106|version=0)` (lines 101-102).

Overall, every generated codec can describe itself, which makes SBE messages loggable without writing a printer for each type.
