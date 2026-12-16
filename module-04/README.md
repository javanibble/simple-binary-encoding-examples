# Module 4: Repeating Groups

This module adds lists to a message. A repeating group is a counted run of fixed-size elements after the block; groups can nest, they must be written and read in schema order, and their header (the dimension type) decides how big they can get. Most of the traps here fail silently, so the tests show what goes wrong as well as what goes right.

## Table of Contents

- [Module 4: Repeating Groups](#module-4-repeating-groups)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Account Statements](#the-domain-account-statements)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Repeating Groups](#section-1-repeating-groups)
    - [Section 2: Nested Groups](#section-2-nested-groups)
    - [Section 3: Encoding Order](#section-3-encoding-order)
    - [Section 4: Group Dimensions](#section-4-group-dimensions)

## The Domain: Account Statements

The schema [`account-statement.xml`](src/main/resources/sbe/account-statement.xml) (schema id 104) declares `AccountStatement`: a 28-byte block (account, statement number, opening and closing balance) followed by two groups. `entries` has one 25-byte element per booking, each with a nested `tags` group of 8-character codes. `dailyBalances` uses a custom dimension type, `dayGroupSize`, whose one-byte count allows at most 31 elements.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating an `Entry` | The amount must be positive and every tag 1 to 8 upper-case letters | Throws `IllegalArgumentException` |
| Creating a `DailyBalance` | The day must be 1 to 31 | Throws `IllegalArgumentException` |
| Creating a `Statement` | At most 31 daily balances, and opening balance plus entries must equal the closing balance | Throws `IllegalArgumentException` or `UnbalancedStatementException` |
| `StatementCodec` | Writes and reads the block, then `entries` with their `tags`, then `dailyBalances`, in schema order | Decoding garbage usually ends in one of the rules above |

### Production classes

| Class | Purpose |
| --- | --- |
| [`Statement`](src/main/java/com/javanibble/statements/Statement.java) | The statement and its balance rule, with credit and debit totals |
| [`Entry`](src/main/java/com/javanibble/statements/Entry.java) | One booking, with its direction and tags |
| [`DailyBalance`](src/main/java/com/javanibble/statements/DailyBalance.java) | The balance at the end of one day |
| [`UnbalancedStatementException`](src/main/java/com/javanibble/statements/UnbalancedStatementException.java) | Reports the expected and actual closing balance |
| [`StatementCodec`](src/main/java/com/javanibble/statements/StatementCodec.java) | Writes and reads both groups and the nested group |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleStatements`](src/test/java/com/javanibble/module_04/support/SampleStatements.java) | `january()` with three entries and two daily balances (172 bytes encoded), `quiet()` with none (43 bytes), and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-04` | 26 tests pass |
| Run one class | `mvn test -pl module-04 -Dtest=EncodingOrderTest` | 7 tests pass |
| Run one method | `mvn test -pl module-04 -Dtest=NestedGroupsTest#skippingTheNestedGroupReadsGarbage` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_04`](src/test/java/com/javanibble/module_04).

### Section 1: Repeating Groups

#### What You Will Learn

[`RepeatingGroupsTest`](src/test/java/com/javanibble/module_04/section_01/RepeatingGroupsTest.java) writes and reads the `entries` group. It builds on the fixed block from Module 1. You'll learn:

* A group is written as a count, then one `next()` per element. `entriesCount(2)` returns the group encoder, and each `next()` moves the same flyweight to the following element (lines 42-45).
* `next()` past the count throws `NoSuchElementException`, on both sides (lines 55-58 and line 86).
* A group decoder is `Iterable`. A for-each loop reads every entry (lines 65-71), and `hasNext()`/`next()` work too (lines 77-85). Nested groups must still be walked; Section 4.2 explains why.
* Each group starts with its own header. Right after the block, two `uint16` values give the element size (25) and the count (3), 4 bytes in all (lines 93-97).
* The message length grows with the elements. An empty statement is 8 + 28 + 4 + 3 = 43 bytes, and January adds three entries, their tags and two daily balances to reach 172 (lines 104-109).
* The domain codec writes a list per group. [`StatementCodec`](src/main/java/com/javanibble/statements/StatementCodec.java) writes `entries` and their `tags` (lines 48-59) and then `dailyBalances` (lines 61-64), and the round trip is exact (lines 116-120 of the test).

Overall, a repeating group is a small header followed by identical fixed-size elements, written and read with the same reused flyweight.

### Section 2: Nested Groups

#### What You Will Learn

[`NestedGroupsTest`](src/test/java/com/javanibble/module_04/section_02/NestedGroupsTest.java) reads the `tags` group inside each entry. It builds on Section 4.1. You'll learn:

* Nested groups are read with nested loops. Each entry's tags follow that entry's fields, so the inner loop runs inside the outer one (lines 39-45).
* Every element has its own nested count: 2, 1 and 0 tags (lines 52-58).
* Skipping a nested group reads garbage. If entry 1's tags are never read, the decoder looks for entry 2 where those tags really are, and `entryId` is wrong without any error (lines 63-69).
* `sbeSkip()` moves past an element and everything nested in it, so the next element is read correctly (lines 74-77).
* Fixed fields can still be read after the nested group. They sit at the element's own offset, so `entryId` and `amountCents` work after the tags were walked (lines 82-88).

Overall, a nested group sits inside each element on the wire, so the reader has to walk or skip it before moving to the next element.

### Section 3: Encoding Order

#### What You Will Learn

[`EncodingOrderTest`](src/test/java/com/javanibble/module_04/section_03/EncodingOrderTest.java) shows that groups are positional: nothing on the wire says which group is which. It builds on Sections 4.1 and 4.2. You'll learn:

* Groups written out of order are misread. With `dailyBalances` written first, the decoder takes its 3-byte header for the entries header and reports an element size of 9 and a count of 1281 (lines 39-45).
* Calling a group getter twice doesn't restart. After walking `entries`, a second `entries()` reads the `dailyBalances` header and returns a count of 258 (lines 50-56).
* `sbeRewind()` starts again from the first group (lines 61-67).
* An empty group still writes its header. The quiet statement has a zero count followed by the second group's header, and nothing else (lines 72-77).
* `resetCountToIndex()` fixes a count that was too high. Five entries were promised and two written, and the call rewrites the count already in the header (lines 82-90).
* The total length is known only after walking. `encodedLength()` is just the block until the groups are read, while `sbeDecodedLength()` walks everything (lines 95-99).
* A count that is too high is caught only by luck. "Entry 2" is read from the next header and the zeros after it, and only `Entry`'s rule on positive amounts rejects it (lines 104-112). Module 8 turns on checks that catch order mistakes as they happen.

Overall, groups must be written and read in schema order with honest counts, because the wire has no markers to recover from a mistake.

### Section 4: Group Dimensions

#### What You Will Learn

[`GroupDimensionsTest`](src/test/java/com/javanibble/module_04/section_04/GroupDimensionsTest.java) compares the standard `groupSizeEncoding` with the custom `dayGroupSize`. It builds on the group header from Section 4.1. You'll learn:

* The default dimension is 4 bytes and allows up to 65,534 elements (lines 41-42).
* A custom dimension changes the header and the limit. `dayGroupSize` has a one-byte count with `maxValue="31"`, so its header is 3 bytes and the maximum count is 31 (lines 48-50).
* The encoder enforces the count's range, unlike field ranges. 32 daily balances throw `count outside allowed range: count=32`, and so does a count of -1 (lines 57-65).
* A full month of 31 days fits and round-trips (lines 70-79).
* The domain refuses first. [`Statement`](src/main/java/com/javanibble/statements/Statement.java) checks the same 31-element limit (lines 33-34), so the error names the rule instead of coming from inside the encoder (lines 90-91 of the test).
* The element size is read from the wire. The decoder's `actingBlockLength()` comes from the group header, which is what makes adding fields to a group element safe (lines 104-105). Module 7.3 relies on this.

Overall, the dimension type is the group's header: it decides how many elements a group can hold and tells the reader how big each one is.
