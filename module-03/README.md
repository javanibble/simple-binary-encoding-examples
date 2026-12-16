# Module 3: Composites, Enums and Sets

This module moves from single fields to structured types. Composites group fields that belong together, decimals and timestamps are built from composites by convention, enums map names to small numbers or characters, sets pack yes/no choices into bits, and refs let you reuse a type inside another. Every one of them is still inlined in the fixed block, so the message keeps a fixed size.

## Table of Contents

- [Module 3: Composites, Enums and Sets](#module-3-composites-enums-and-sets)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Credit Transfers](#the-domain-credit-transfers)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Composite Types](#section-1-composite-types)
    - [Section 2: Decimals, Timestamps and Dates](#section-2-decimals-timestamps-and-dates)
    - [Section 3: Enums](#section-3-enums)
    - [Section 4: Sets](#section-4-sets)
    - [Section 5: Refs and Nested Composites](#section-5-refs-and-nested-composites)

## The Domain: Credit Transfers

The schema [`credit-transfer.xml`](src/main/resources/sbe/credit-transfer.xml) (schema id 103) declares one message, `CreditTransfer`: money moving from a debtor's account to a creditor's. It uses a `Money` composite with a constant exponent, a `Decimal` with a floating exponent, a nanosecond timestamp, a day-count date, a numeric enum (`CurrencyCode`), a character enum (`Scheme`), a set (`TransferFlags`), a `Route` made of two `Party` refs, and a constant enum field. The block is 132 bytes.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating a `Party` | Needs a valid-looking IBAN, BIC and two-letter country code | Throws `IllegalArgumentException` |
| Creating a `CreditTransfer` | The amount and FX rate must be positive, and debtor and creditor must be different accounts | Throws `IllegalArgumentException` |
| Amounts | Must fit in two decimal places, because `Money` has a fixed exponent of -2 | `WireFormats.toMinorUnits` throws `ArithmeticException: Rounding necessary` |
| Dates | Must lie between 1970-01-01 and 2149-06-05, the range of a `uint16` day count | `WireFormats.toEpochDay16` throws `ArithmeticException` |
| Currency | Must be one of the schema's `CurrencyCode` values | `TransferCodec.encode` throws `IllegalArgumentException` |

### Production classes

| Class | Purpose |
| --- | --- |
| [`CreditTransfer`](src/main/java/com/javanibble/transfers/CreditTransfer.java) | The transfer, using `BigDecimal`, `Instant`, `LocalDate` and an `EnumSet` of options |
| [`Party`](src/main/java/com/javanibble/transfers/Party.java) | One side of a transfer: IBAN, BIC and country |
| [`PaymentScheme`](src/main/java/com/javanibble/transfers/PaymentScheme.java) | The domain's own enum, mapped to the generated `Scheme` |
| [`TransferOption`](src/main/java/com/javanibble/transfers/TransferOption.java) | The domain's own options, mapped to the bits of `TransferFlags` |
| [`WireFormats`](src/main/java/com/javanibble/transfers/WireFormats.java) | Exact conversions between Java types and their wire forms: minor units, mantissa and exponent, epoch nanoseconds, day counts |
| [`TransferCodec`](src/main/java/com/javanibble/transfers/TransferCodec.java) | Writes and reads every composite, enum and set of the message |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleTransfers`](src/test/java/com/javanibble/module_03/support/SampleTransfers.java) | Two parties (`JANE`, `MAX`), `sepaInstant()` in EUR, `swiftInUsd()` with an FX rate, and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-03` | 34 tests pass |
| Run one class | `mvn test -pl module-03 -Dtest=SetsTest` | 7 tests pass |
| Run one method | `mvn test -pl module-03 -Dtest=EnumsTest#anUnknownValueThrowsFromTheGetter` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_03`](src/test/java/com/javanibble/module_03).

### Section 1: Composite Types

#### What You Will Learn

[`CompositeTypesTest`](src/test/java/com/javanibble/module_03/section_01/CompositeTypesTest.java) writes and reads the `Money` composite and fills every composite through the domain codec. You'll learn:

* A composite field returns a flyweight for the composite. `encoder.amount()` hands back a `MoneyEncoder`, and the decoder's `amount()` a `MoneyDecoder` whose constant `exponent` reads -2 (lines 37-44).
* The setter chain moves into the composite. `amount().mantissa(100L)` returns the `MoneyEncoder`, so keep the message encoder in a variable to go on (lines 51-55).
* The composite flyweight is reused. Each call to `amount()` returns the same object, re-wrapped (line 63).
* A composite is inlined in the block. `Money` is 8 bytes (its exponent is constant), it starts at offset 8, and `currency` follows at 16 (lines 68-70).
* The domain codec fills them all. [`TransferCodec`](src/main/java/com/javanibble/transfers/TransferCodec.java) writes the amount, FX rate, timestamp and route through their flyweights (lines 50-60), and the round trip gives back an equal record (lines 77-82 of the test).
* The message header is just a composite too: 8 bytes with `version` at offset 6 (lines 87-89).

Overall, a composite is a named group of fields laid out back to back inside the block, reached through its own reusable flyweight.

### Section 2: Decimals, Timestamps and Dates

#### What You Will Learn

[`DecimalsAndTimestampsTest`](src/test/java/com/javanibble/module_03/section_02/DecimalsAndTimestampsTest.java) shows that SBE has no decimal or time types: they are composites and integers used by convention. It builds on the composites from Section 3.1. You'll learn:

* A fixed exponent sends only the mantissa. €1250.50 travels as 125050, and the constant exponent -2 turns it back into a `BigDecimal` (lines 46-50).
* A floating exponent travels with the value. The FX rate 1.0825 is mantissa 10825 and exponent -4, so `Decimal` costs 9 bytes (lines 55-59).
* Lost cents are refused, not rounded. [`WireFormats.toMinorUnits`](src/main/java/com/javanibble/transfers/WireFormats.java) uses `RoundingMode.UNNECESSARY` (line 28 of `WireFormats`), so 0.125 throws while 7.5 becomes 750 (lines 65-68).
* A nanosecond timestamp keeps every digit. The `unit` constant is 9, and the `Instant` comes back with its 123456789 nanoseconds (lines 73-78).
* `epoch` and `timeUnit` are metadata on the field, nothing more (lines 83-84).
* Every representation runs out somewhere. Signed nanoseconds overflow in 2262 (lines 89-90), and a `uint16` day count ends on 2149-06-05; 2026-01-15 is day 20468 (lines 95-99).

Overall, decimals and timestamps are integers with an agreed meaning; convert them exactly, and know where each one runs out.

### Section 3: Enums

#### What You Will Learn

[`EnumsTest`](src/test/java/com/javanibble/module_03/section_03/EnumsTest.java) uses `CurrencyCode` (encoded as a `uint8`) and `Scheme` (encoded as a `char`). You'll learn:

* A numeric enum stores its number. USD is the byte 3 on the wire, and `CurrencyCode.USD.value()` says so (lines 41-45).
* A character enum stores one character. SEPA Instant is the letter `I` (lines 50-53).
* `get(value)` looks a constant up by its wire value, and the type's null value maps to `NULL_VAL` (lines 58-60).
* An unknown value throws from the getter. A 9 in the currency byte makes `currency()` throw `IllegalArgumentException: Unknown value: 9`, while `currencyRaw()` returns 9 without throwing (lines 66-71). Module 7.4 shows how old readers cope with new values.
* An unset enum isn't its first value. A zeroed buffer holds 0, and EUR is 1, so reading it throws `Unknown value: 0` (lines 76-79).
* A constant enum field is read from the schema. `channel()` returns `ONLINE` even over an empty buffer; its encoded length says 1, yet it sits at `BLOCK_LENGTH` and nothing is written (lines 85-92).
* Keep a domain enum separate. [`TransferCodec`](src/main/java/com/javanibble/transfers/TransferCodec.java) maps `PaymentScheme` to `Scheme` and back with exhaustive switches (lines 83-97), and a currency the schema lacks fails at `CurrencyCode.valueOf` (line 46, tested at lines 98-104).

Overall, an SBE enum is a small number with names attached, and every value the schema doesn't list is an error the reader must expect.

### Section 4: Sets

#### What You Will Learn

[`SetsTest`](src/test/java/com/javanibble/module_03/section_04/SetsTest.java) works with `TransferFlags`, four choices packed into one `uint8`. You'll learn:

* Each choice is one bit. `urgent` and `payeeConfirmed` set bits 0 and 2, so the raw value is `0b0101` (lines 41-45).
* Setting a choice changes only its own bit. Turning `urgent` off leaves `instant` set (lines 50-54).
* Without `clear()`, old bits survive. A bit left from an earlier message is still set after `urgent(true)` (lines 59-64). Always start with `clear()`.
* An empty set has a raw value of 0 and prints as `{}` (lines 69-72).
* Unknown bits are kept but not named. Bit 7 has no choice in this schema, so the raw value keeps it while `toString` shows only `{urgent}` (lines 77-81).
* Static helpers work on plain bytes. `TransferFlagsEncoder.instant(bits, true)` and `TransferFlagsDecoder.instant(bits)` need no flyweight (lines 86-91).
* The domain codec maps the set to an `EnumSet`. [`TransferCodec.writeFlags`](src/main/java/com/javanibble/transfers/TransferCodec.java) calls `clear()` first (lines 100-105), so a second message written into the same buffer leaks nothing from the first (lines 96-104 of the test).

Overall, a set is a bit field with names; it is compact and fast, but it keeps whatever bits you don't clear.

### Section 5: Refs and Nested Composites

#### What You Will Learn

[`RefsAndNestedCompositesTest`](src/test/java/com/javanibble/module_03/section_05/RefsAndNestedCompositesTest.java) looks at `Route`, a composite of two `Party` refs, each of which refs the `Iban` type. It builds on Section 3.1. You'll learn:

* Nested composites are read by chaining. `route().debtor().iban()` walks two levels down (lines 40-42).
* Two refs to the same type get two offsets. `Party` is 47 bytes and `Route` 94, with the creditor at offset 47 (lines 47-50).
* A ref adds no bytes of its own. The referenced `Iban` is the same 34 bytes as an inline array, and `bic` follows at 34 (lines 56-58).
* Each ref has its own flyweight. `debtor()` and `creditor()` are different objects, 47 bytes apart (lines 63-71).
* The whole block is made of composites: 8 + 8 + 1 + 9 + 1 + 1 + 8 + 2 + 94 = 132 bytes, with the route at offset 38 (lines 76-78).
* Composites print themselves. A decoded party prints as `(iban=...|bic=...|country=DE)` (lines 83-90).
* One helper serves both parties. [`TransferCodec`](src/main/java/com/javanibble/transfers/TransferCodec.java) uses `writeParty` and `readParty` for debtor and creditor alike (lines 125-130), and the decoded parties match the samples (lines 95-103 of the test).

Overall, a ref lets you define a type once and use it many times, and nesting composites still produces one flat, fixed-size block.
