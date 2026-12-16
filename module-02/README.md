# Module 2: Primitive Types and Fields

This module covers what a single field can be: the SBE primitive types and the Java types that carry them, optional fields and their null values, constants that never reach the wire, fixed-length character arrays, and custom types with ranges and metadata. Each lesson shows what the generated code checks and, more often, what it leaves to you.

## Table of Contents

- [Module 2: Primitive Types and Fields](#module-2-primitive-types-and-fields)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Card Authorisations](#the-domain-card-authorisations)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Primitive Types](#section-1-primitive-types)
    - [Section 2: Optional Fields and Null Values](#section-2-optional-fields-and-null-values)
    - [Section 3: Constant Fields](#section-3-constant-fields)
    - [Section 4: Fixed-Length Strings](#section-4-fixed-length-strings)
    - [Section 5: Custom Types and Metadata](#section-5-custom-types-and-metadata)

## The Domain: Card Authorisations

The schema [`card-authorisation.xml`](src/main/resources/sbe/card-authorisation.xml) (schema id 102) declares one message, `CardAuthorisation`: a request to approve a card payment. Its 13 fields use almost every primitive type, an optional `uint8` with a custom null value, an optional `int64`, three character arrays, two custom ranged types and two constants. The block is 80 bytes.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating a `CardAuthorisation` | Currency is three upper-case letters, the PAN is masked, the merchant name isn't blank, `terminalId` fits in 32 unsigned bits, `attempt` is 1 to 254, the UTC offset is -12 to 14 and `riskScore` is 0.0 to 1.0 | Throws `IllegalArgumentException`, or `NullPointerException` for a `null` |
| `AuthorisationCodec.encode` | `amountMinor` and `merchantCategory` must be inside the ranges the schema declares | Throws `FieldOutOfRangeException` before writing anything |
| Optional fields | An empty `OptionalInt` or `OptionalLong` is written as the field's null value, and read back as empty | Not applicable |

### Production classes

| Class | Purpose |
| --- | --- |
| [`CardAuthorisation`](src/main/java/com/javanibble/payments/CardAuthorisation.java) | The request and its rules, with `OptionalInt`/`OptionalLong` for the optional fields |
| [`AuthorisationCodec`](src/main/java/com/javanibble/payments/AuthorisationCodec.java) | Maps the record to the generated codecs, translating null values and checking the schema's ranges |
| [`FieldOutOfRangeException`](src/main/java/com/javanibble/payments/FieldOutOfRangeException.java) | Reports the field, the value and the allowed range |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleAuthorisations`](src/test/java/com/javanibble/module_02/support/SampleAuthorisations.java) | `coffee()` (EUR, no cashback), `groceriesWithCashback()` (GBP, no attempt count), `coffeeFor(amount)` and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-02` | 30 tests pass |
| Run one class | `mvn test -pl module-02 -Dtest=FixedLengthStringsTest` | 7 tests pass |
| Run one method | `mvn test -pl module-02 -Dtest=PrimitiveTypesTest#outOfRangeValuesAreTruncatedSilently` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_02`](src/test/java/com/javanibble/module_02).

### Section 1: Primitive Types

#### What You Will Learn

[`PrimitiveTypesTest`](src/test/java/com/javanibble/module_02/section_01/PrimitiveTypesTest.java) writes each primitive type through the generated encoder and reads it back. It builds on the fixed fields from Module 1.4. You'll learn:

* Unsigned types widen in Java. A `uint8` is a `short`, a `uint16` an `int` and a `uint32` a `long`, so 4,000,000,000 fits in `terminalId`, which still takes 4 bytes on the wire (lines 36-43).
* Signed types keep their size, but lose one value. An `int8` is a `byte`, and its minimum is -127, because -128 is reserved as the null value (lines 48-51). Section 2.2 covers null values.
* A `uint64` has no wider Java type. A value above `Long.MAX_VALUE` comes back negative; the bits are right, and `Long.toUnsignedString` shows the real number (lines 56-61).
* Out-of-range values are truncated without a word. 70,000 in a `uint16` reads back as 4,464, and -1 in a `uint32` as 4,294,967,295 (lines 66-71). Section 2.5 shows how the domain codec guards against this.
* `float` is IEEE 754. `0.1f` round-trips exactly as a float but isn't 0.1 as a double, which is why money is never a float (lines 76-79). Module 3.2 shows decimals.
* Fields are packed with no padding. The encoded lengths add up to the 80-byte `BLOCK_LENGTH`, and `terminalId` sits at offset 21, which isn't a multiple of 4 (lines 85-99).

Overall, each SBE type maps to the smallest Java type that can hold it, and the encoder trusts you to stay inside its range.

### Section 2: Optional Fields and Null Values

#### What You Will Learn

[`OptionalFieldsTest`](src/test/java/com/javanibble/module_02/section_02/OptionalFieldsTest.java) shows how SBE marks a missing value without leaving bytes out. You'll learn:

* An optional field still takes its full size; "missing" is a reserved value. The defaults are `Long.MIN_VALUE` for `int64`, 65535 for `uint16`, NaN for `float` and 0 for `char` (lines 37-40).
* A schema can choose its own null value. `Attempt` declares `nullValue="0"`, and the generated `attemptNullValue()` returns 0, while `attemptMinValue()` isn't adjusted to match (lines 45-47).
* A missing value is written as the null value. The groceries sample has no attempt count, and the decoder reads `attemptNullValue()` (lines 52-57).
* The domain codec turns null values into empty optionals. [`AuthorisationCodec`](src/main/java/com/javanibble/payments/AuthorisationCodec.java) writes `attemptNullValue()` and `cashbackMinorNullValue()` for empty optionals (lines 51-56) and compares against them when decoding (lines 76 and 79), so the round trip is exact (lines 63-69 of the test).
* An optional you forget to set isn't null. The buffer was zeroed, so `cashbackMinor` reads 0, which is a real amount (lines 74-81). Always set every optional field.
* Nothing stops a null value in a required field. `riskScore` is required, yet NaN is written and read back, and only the metadata says "required" (lines 86-93).

Overall, SBE has no "absent" on the wire; an optional field is a convention about one reserved value, and both sides must honour it.

### Section 3: Constant Fields

#### What You Will Learn

[`ConstantFieldsTest`](src/test/java/com/javanibble/module_02/section_03/ConstantFieldsTest.java) looks at `channel` ("POS") and `protocolVersion` (3), whose values are fixed in the schema. You'll learn:

* A constant comes from the schema, not the buffer. The decoder returns "POS" and 3 (lines 38-39) even when wrapped over a buffer of zeros (lines 45-49).
* Constants take no space. Their encoded length is 0, and they sit "at" offset 80, the end of the block (lines 54-57).
* The encoder has no setter for a constant. A reflective scan finds setters for `merchantName` and `amountMinor` but none for `channel` or `protocolVersion` (lines 63-64, using the helper at lines 77-83), yet the encoder can still read the constant (line 67).
* The presence of every field is in the generated metadata: `constant`, `optional` or `required` (lines 72-74).

Overall, a constant is part of the contract both sides compile in, so it costs nothing on the wire and cannot be got wrong by the sender.

### Section 4: Fixed-Length Strings

#### What You Will Learn

[`FixedLengthStringsTest`](src/test/java/com/javanibble/module_02/section_04/FixedLengthStringsTest.java) writes text into `char` arrays of a fixed length: `currency` (3), `maskedPan` (19) and `merchantName` (22). You'll learn:

* Shorter text is padded with zero bytes. "Cafe" fills 4 of the 22 bytes, and the rest are 0 (lines 37-43).
* Text that fills the array has no terminator. A 22-character name is stored and read back whole (lines 48-53).
* Text that is too long is rejected, unlike numbers. The encoder throws `IndexOutOfBoundsException: String too large for copy: byte length=31` (lines 58-60).
* A zero byte ends the text; a space doesn't. "EU" reads back as "EU", and a trailing space in "4921 " is kept (lines 65-69).
* The character encoding matters. With `US-ASCII`, "Café Zürich" comes back as "Caf? Z?rich" (lines 74-77). Module 5 uses UTF-8 var data for text like this.
* You can avoid `String` altogether. `getCurrency(byte[], int)` copies the bytes and `currency(int)` reads one (lines 82-89), and `getMaskedPan(Appendable)` appends straight to a `StringBuilder` (lines 94-99).

Overall, a fixed-length string is a byte array with zero padding: cheap to read, but its length and its character set are part of the schema.

### Section 5: Custom Types and Metadata

#### What You Will Learn

[`CustomTypesTest`](src/test/java/com/javanibble/module_02/section_05/CustomTypesTest.java) uses the named types `AmountMinor` and `MerchantCategoryCode`, which add a range and a description to a primitive. It builds on the truncation trap from Section 2.1. You'll learn:

* A custom type's range becomes generated constants. `amountMinorMinValue()` is 1, its maximum is 99,999,999,999, and `merchantCategoryMaxValue()` is 9,999 (lines 35-37).
* The encoder ignores the range. An amount of 0 is written and read back without complaint (lines 42-48).
* So the domain codec enforces it. [`AuthorisationCodec`](src/main/java/com/javanibble/payments/AuthorisationCodec.java) checks both ranges before it writes (lines 40-43) and throws `FieldOutOfRangeException` naming the field and its limits; the test also checks that nothing was written (lines 55-61).
* A semantic type set on a field is metadata only. `amountMinor` reports "Amt" and `currency` reports "Currency", and a field without one reports an empty string (lines 66-68).
* Field ids and versions come from the schema. `authorisationIdId()` is 1, `merchantNameId()` is 11, and `amountMinorSinceVersion()` is 0 (lines 73-75). Module 7 adds fields in later versions.
* Characters have a range too: printable US-ASCII, 32 to 126 (lines 81-83).

Overall, a custom type documents what a value means and what range it may take, but checking that range is your codec's job.
