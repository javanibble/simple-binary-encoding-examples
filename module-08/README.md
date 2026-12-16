# Module 8: Safe Flyweight Usage

Modules 4 and 5 showed that writing or reading a message in the wrong order fails silently. This module turns on SBE's precedence checks (`-Dsbe.generate.precedence.checks=true`), which add a state machine to every generated codec and throw as soon as a field is used out of order. It then covers the mistakes no check can catch: keeping flyweights, keeping views into a reused buffer, and abandoning half-written messages.

## Table of Contents

- [Module 8: Safe Flyweight Usage](#module-8-safe-flyweight-usage)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Payment Batches](#the-domain-payment-batches)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Encoding Order Checks](#section-1-encoding-order-checks)
    - [Section 2: Decoding Order Checks](#section-2-decoding-order-checks)
    - [Section 3: Reading Precedence Failures](#section-3-reading-precedence-failures)
    - [Section 4: Flyweight Pitfalls](#section-4-flyweight-pitfalls)

## The Domain: Payment Batches

The schema [`payment-batch.xml`](src/main/resources/sbe/payment-batch.xml) (schema id 108) declares `PaymentBatch`: a block (batch id, debtor account, creation time), a `payments` group whose elements mix fixed fields (`paymentId`, `amountCents`) with var data (`creditorName`, `remittance`), and a trailing `batchReference`. That mix gives the order checks something to enforce at every level. The module's [`pom.xml`](pom.xml) passes `-Dsbe.generate.precedence.checks=true` to SbeTool.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating a `BatchPayment` | A positive amount and a creditor name of 1 to 254 ASCII characters | Throws `IllegalArgumentException` |
| Creating a `PaymentBatch` | 1 to 1000 payments with unique ids | Throws `IllegalArgumentException` |
| `BatchCodec.encode` | Writes every field in schema order and calls `checkEncodingIsComplete()` | The generated codec throws `IllegalStateException` |
| `BatchCodec.totalCents` | Sums the amounts, skipping each element's var data explicitly | Not applicable |

### Production classes

| Class | Purpose |
| --- | --- |
| [`PaymentBatch`](src/main/java/com/javanibble/batch/PaymentBatch.java) | The batch and its rules, with `totalCents()` |
| [`BatchPayment`](src/main/java/com/javanibble/batch/BatchPayment.java) | One payment in the batch |
| [`BatchCodec`](src/main/java/com/javanibble/batch/BatchCodec.java) | Encodes, decodes and totals a batch in the order the checks demand |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleBatches`](src/test/java/com/javanibble/module_08/support/SampleBatches.java) | `supplierRun()`, three payments totalling 178000 cents, and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-08` | 20 tests pass. The failure demo is excluded |
| Run one class | `mvn test -pl module-08 -Dtest=DecodingOrderChecksTest` | 7 tests pass |
| Run one method | `mvn test -pl module-08 -Dtest=EncodingOrderChecksTest#aMissingElementIsCaughtAtTheEnd` | 1 test passes |
| Run the failure demo | `mvn test -pl module-08 -Dtest=PrecedenceFailuresDemoTest -DexcludedGroups=none` | `BUILD FAILURE`, as intended: 5 tests, 5 errors |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_08`](src/test/java/com/javanibble/module_08).

### Section 1: Encoding Order Checks

#### What You Will Learn

[`EncodingOrderChecksTest`](src/test/java/com/javanibble/module_08/section_01/EncodingOrderChecksTest.java) breaks the write order of a `PaymentBatch` in every way the checks catch. It builds on the order rules from Modules 4.3 and 5.1. You'll learn:

* Fixed fields in the block can still be set in any order, even twice (lines 32-34).
* Var data before the group is refused. The message names the field, the current state and the transitions allowed from it (lines 39-42).
* Var data inside an element must follow schema order. `remittance` before `creditorName` throws (lines 47-52).
* Once var data is written, the element's fixed fields are closed. Setting `amountCents` after `creditorName` throws (lines 57-62).
* `next()` is refused until the element is complete. Moving on without `remittance` throws (lines 67-72).
* `checkEncodingIsComplete()` catches what is missing at the end. A batch that promised two payments and wrote one fails with `Not fully encoded, current state: ...` (lines 77-83).
* The domain codec follows the rules. [`BatchCodec.encode`](src/main/java/com/javanibble/batch/BatchCodec.java) writes the block, each element and the reference in order (lines 40-53) and ends with `checkEncodingIsComplete()` (line 54), so the round trip passes (lines 88-92 of the test).

Overall, precedence checks turn the silent ordering mistakes of earlier modules into immediate, descriptive exceptions on the encoding side.

### Section 2: Decoding Order Checks

#### What You Will Learn

[`DecodingOrderChecksTest`](src/test/java/com/javanibble/module_08/section_02/DecodingOrderChecksTest.java) reads the sample batch out of order. A `@BeforeEach` writes it with the domain codec (lines 31-33). You'll learn:

* Reading var data before the group is refused, with the state named (lines 38-40).
* An element's var data must be visited before `next()`. The same mistake read garbage silently in Module 4.2; here it throws (lines 45-50).
* Skipping counts as visiting. `skipCreditorName()` and `skipRemittance()` let `next()` go ahead (lines 55-60), and `sbeSkip()` passes a whole element at once (lines 65-69).
* The checks are stricter than the format. Reading `amountCents` after `creditorName` is refused, although the bytes would be right (lines 74-80).
* `sbeRewind()` resets the state machine as well as the position (lines 85-90).
* The domain codec skips explicitly. [`BatchCodec.totalCents`](src/main/java/com/javanibble/batch/BatchCodec.java) reads only the amounts and skips both var data fields per element (lines 83-87), totalling 178000 (line 95 of the test).

Overall, the decoder's state machine enforces the same single pass as the encoder's: block, groups element by element, then var data.

### Section 3: Reading Precedence Failures

#### What You Will Learn

[`PrecedenceFailuresDemoTest`](src/test/java/com/javanibble/module_08/section_03/PrecedenceFailuresDemoTest.java) is tagged `expected-failure-tests`, so the normal build skips it. Every test throws on purpose, and a comment above each call shows the message. It repeats the cases from Sections 8.1 and 8.2. You'll learn:

* The message has three parts: what you tried, the state you were in, and the transitions that state allows. Writing the reference first lists the block fields and the group count as the way forward (lines 32-36).
* State names describe the position. `V0_PAYMENTS_N_CREDITORNAME_DONE` means version 0, in the payments group, past the first element, with `creditorName` written (lines 45-48).
* `checkEncodingIsComplete()` lists what would finish the message, such as `payments.next()` (lines 56-58).
* Reading a group twice is refused, with the state the first pass left behind (lines 67-70).
* An unwrapped codec is in state `NOT_WRAPPED`, and its only transition is `wrap` (lines 75-77).
* The message points to the diagram in the codec's own Javadoc, `PaymentBatchEncoder#CodecStates` (lines 34-35).

Overall, a precedence failure tells you where you are and where you may go next; read the state name and the allowed transitions before anything else.

### Section 4: Flyweight Pitfalls

#### What You Will Learn

[`FlyweightPitfallsTest`](src/test/java/com/javanibble/module_08/section_04/FlyweightPitfallsTest.java) covers the mistakes that precedence checks don't catch, and one that they do. It builds on flyweights from Module 1.2. You'll learn:

* Collecting a group flyweight collects one object. Three loop iterations add the same instance three times (lines 47-54).
* Copy values out instead. Read `paymentId` into your own list while the flyweight points at each element (lines 61-68).
* A wrapped view follows the buffer. A name wrapped with `wrapCreditorName` changes when the buffer is reused for the next message, while a copied `String` doesn't (lines 73-83).
* Re-wrapping starts a new message. A half-written message is abandoned, and the encoder starts again from the block (lines 88-93).
* An unwrapped codec is refused. With checks on, using a decoder that was never wrapped throws in state `NOT_WRAPPED` (lines 98-100).
* The checks can be switched off at run time. The generated flag follows Agrona's bounds-check setting, so they are on here because `agrona.disable.bounds.checks` isn't set (lines 105-109).

Overall, a flyweight is a moving window, not a value; copy out what you keep, and let the precedence checks guard the order in tests and development.
