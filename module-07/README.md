# Module 7: Schema Evolution

This module changes a schema while old and new programs keep talking. Version 1 of the consent schema adds block fields, a group field, var data, an enum value and a set choice, all in ways that version 0 readers survive. Each section runs both directions: a new reader on an old message and an old reader on a new message. The last section breaks the rules on purpose and shows that nothing on the wire warns you.

## Table of Contents

- [Module 7: Schema Evolution](#module-7-schema-evolution)
  - [Table of Contents](#table-of-contents)
  - [The Domain: Open-Banking Consents](#the-domain-open-banking-consents)
    - [Three schemas, four sets of codecs](#three-schemas-four-sets-of-codecs)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Adding Fields with sinceVersion](#section-1-adding-fields-with-sinceversion)
    - [Section 2: Old Decoders, New Messages](#section-2-old-decoders-new-messages)
    - [Section 3: Evolving Groups and Var Data](#section-3-evolving-groups-and-var-data)
    - [Section 4: Enum and Set Evolution](#section-4-enum-and-set-evolution)
    - [Section 5: Breaking Changes](#section-5-breaking-changes)

## The Domain: Open-Banking Consents

A consent records what a third-party provider (TPP) may do with a customer's accounts. The current schema, [`consent.xml`](src/main/resources/sbe/consent.xml) (schema id 107, version 1), grew from version 0 by adding `frequencyPerDay` and `lastActionEpochMillis` to the end of the block, `currency` to the end of each `accounts` element, `redirectUri` after `tppName`, the `EXPIRED` status and the `initiatePayments` permission. It also marks `channelCode` as deprecated. Version 1's block is 37 bytes against version 0's 27, and each account element is 37 bytes against 34.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating a `Consent` | `frequencyPerDay`, when present, is 1 to 65534; the TPP name isn't blank | Throws `IllegalArgumentException` |
| Creating a `ConsentAccount` | The IBAN is 1 to 34 characters; a currency, when present, is three upper-case letters | Throws `IllegalArgumentException` |
| `ConsentCodec.decode` | Reads version 0 and version 1 messages; fields the sender didn't have become empty optionals | Not applicable |
| `LegacyConsentReader.read` | Reads any version with version 0 codecs; status values it can't name become `"UNKNOWN"` | Not applicable |

### Three schemas, four sets of codecs

The module's [`pom.xml`](pom.xml) runs SbeTool three times, so old and new codecs can be tested side by side.

| Package | From | Plays the part of |
| --- | --- | --- |
| `com.javanibble.consents.sbe` | `consent.xml` | The current producer and consumer (version 1) |
| `com.javanibble.consents.sbe.v0` | [`consent-v0.xml`](src/main/resources/sbe/consent-v0.xml), with `-Dsbe.decode.unknown.enum.values=true` | An old consumer compiled against version 0 |
| `com.javanibble.consents.sbe.broken` | [`consent-broken.xml`](src/main/resources/sbe/consent-broken.xml) | A careless version 1 that inserts a field and changes a type |
| `com.javanibble.consents.sbe.transformed` | `consent.xml` with `-Dsbe.schema.transform.version=107:0` | SbeTool's own attempt to cut version 1 back to version 0 |

### Production classes

| Class | Purpose |
| --- | --- |
| [`Consent`](src/main/java/com/javanibble/consents/Consent.java) | The current consent, with optionals for the fields version 0 senders don't send |
| [`ConsentAccount`](src/main/java/com/javanibble/consents/ConsentAccount.java) | An IBAN with an optional currency |
| [`ConsentState`](src/main/java/com/javanibble/consents/ConsentState.java), [`Permission`](src/main/java/com/javanibble/consents/Permission.java) | The domain's enums, including the version 1 additions |
| [`ConsentCodec`](src/main/java/com/javanibble/consents/ConsentCodec.java) | Version 1 codec that reads both versions |
| [`LegacyConsent`](src/main/java/com/javanibble/consents/LegacyConsent.java), [`LegacyConsentReader`](src/main/java/com/javanibble/consents/LegacyConsentReader.java) | What an old consumer sees, read with the version 0 codecs |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleConsents`](src/test/java/com/javanibble/module_07/support/SampleConsents.java) | `fullVersion1()` with every new field, `expiredWithPayments()` with the new enum value and set choice, and `writeVersion0(...)`, which writes a message as an old producer would |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-07` | 30 tests pass |
| Run one class | `mvn test -pl module-07 -Dtest=BreakingChangesTest` | 6 tests pass |
| Run one method | `mvn test -pl module-07 -Dtest=SinceVersionTest#theNullValueIsReturnedNotRead` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_07`](src/test/java/com/javanibble/module_07).

### Section 1: Adding Fields with sinceVersion

#### What You Will Learn

[`SinceVersionTest`](src/test/java/com/javanibble/module_07/section_01/SinceVersionTest.java) reads a version 0 message with the version 1 decoder. It builds on optional fields (Module 2.2) and the header (Module 1.3). You'll learn:

* The schema records when each field arrived. The codecs are version 1, and `frequencyPerDaySinceVersion()` is 1 while `consentIdSinceVersion()` is 0 (lines 39-41).
* New fields go at the end of the block. `frequencyPerDay` starts at 27, the end of the version 0 block, and the block grows to 37 (lines 46-48).
* The header gives the acting version. A version 0 message says version 0 and a block of 27, and the decoder uses both; old fields read as normal (lines 53-58).
* Newer fields read as their null value. Comparing `actingVersion()` with `frequencyPerDaySinceVersion()` tells you whether a field was sent, and the getters return 65535 and `Long.MIN_VALUE` (lines 63-69).
* The null value is returned, not read. In a version 0 message, the bytes where `frequencyPerDay` would be hold the group header (34), yet the getter returns 65535 because it checks the version first (lines 74-81).
* The domain codec maps "not sent" to empty. [`ConsentCodec`](src/main/java/com/javanibble/consents/ConsentCodec.java) compares against the null values (lines 95-97), so a version 0 message gives empty optionals (lines 86-92 of the test), and a version 1 message round-trips (lines 97-102).

Overall, a field added at the end of the block with `sinceVersion` is invisible to old senders and safe for new readers, which see its null value.

### Section 2: Old Decoders, New Messages

#### What You Will Learn

[`OldDecoderNewMessageTest`](src/test/java/com/javanibble/module_07/section_02/OldDecoderNewMessageTest.java) reads a version 1 message with the version 0 codecs in `sbe.v0`. It builds on Section 7.1. You'll learn:

* An old reader ignores what it doesn't know. [`LegacyConsentReader`](src/main/java/com/javanibble/consents/LegacyConsentReader.java) reads the id, state, IBANs and TPP name of a version 1 consent (lines 32-37 of the test).
* The sender's block is used, not the reader's. The version 0 decoder has a block of 27, but the header says 37 and version 1, and the decoder moves past all 37 bytes (lines 44-50).
* Wrapping with your own block length breaks the groups. Fixed fields still line up, but the group header is read from the new fields, so the count is wrong (lines 57-61). Always use `wrapAndApplyHeader`.
* Trailing var data is never read. Version 0 has no getter for `redirectUri`, so its 4-byte length and its text are left behind (lines 66-74).
* A deprecated field still has to be written. Version 1 keeps writing `channelCode`, so the old reader sees 0, not garbage (lines 79-84).

Overall, old readers survive new messages because the header carries the sender's block length; never replace it with your own.

### Section 3: Evolving Groups and Var Data

#### What You Will Learn

[`EvolvingGroupsAndVarDataTest`](src/test/java/com/javanibble/module_07/section_03/EvolvingGroupsAndVarDataTest.java) adds `currency` to the group element and `redirectUri` to the var data. It builds on group headers (Module 4.4) and Sections 7.1 and 7.2. You'll learn:

* A group element grows at its end. Version 1 elements are 37 bytes (IBAN 34 + currency 3), version 0 elements 34 (lines 34-35).
* The group header carries the sender's element size. In a version 0 message the new decoder sees 34 (lines 40-43).
* An old element has no currency. The getter returns an empty string instead of reading the next element's bytes (lines 48-54).
* Old var data still comes first. `tppName` is read as before, and `redirectUri`, which version 0 never wrote, is empty (lines 59-64).
* An old reader steps over new element fields. Element 2 starts 37 bytes after element 1, so the old reader gets the right second IBAN (lines 69-73).
* One codec reads both versions. [`ConsentCodec`](src/main/java/com/javanibble/consents/ConsentCodec.java) turns empty strings into empty optionals (lines 88-92), so both messages decode into the same record type (lines 78-89 of the test).

Overall, groups and var data evolve like the block: add at the end, and let the per-group header and the version tell readers what is really there.

### Section 4: Enum and Set Evolution

#### What You Will Learn

[`EnumEvolutionTest`](src/test/java/com/javanibble/module_07/section_04/EnumEvolutionTest.java) sends `EXPIRED` and `initiatePayments`, both new in version 1, to the version 0 codecs. It builds on enums and sets (Module 3.3 and 3.4). You'll learn:

* An unknown value can decode as `SBE_UNKNOWN`. The version 0 codecs were generated with `sbe.decode.unknown.enum.values=true`, so `status()` returns `SBE_UNKNOWN` instead of throwing, and `statusRaw()` still gives 3 (lines 38-41).
* That option adds a constant. The version 0 enum has `SBE_UNKNOWN` next to `NULL_VAL` and no `EXPIRED` (lines 46-47).
* An unknown set choice is kept but unnamed. Bit 3 is in the raw value, while `toString` shows only `{readAccounts}` (lines 52-56).
* The legacy reader turns the unknown into a word. [`LegacyConsentReader`](src/main/java/com/javanibble/consents/LegacyConsentReader.java) maps `SBE_UNKNOWN` to `"UNKNOWN"` (line 37), and drops the permission it can't name (lines 61-66 of the test).
* The new codec knows everything, so the same message round-trips there (lines 71-74).
* `deprecated` is documentation only. `channelCode` stays at offset 26 in both versions (lines 80-82).

Overall, new enum values and set choices are safe only if old readers expect values they can't name; generate them with `SBE_UNKNOWN` or read the raw value.

### Section 5: Breaking Changes

#### What You Will Learn

[`BreakingChangesTest`](src/test/java/com/javanibble/module_07/section_05/BreakingChangesTest.java) uses the `sbe.broken` codecs, which insert `tenantId` before `customerId` and turn the expiry into `int32` seconds, and the `sbe.transformed` codecs that SbeTool cut back to version 0. You'll learn:

* An old reader accepts a broken message without complaint. The field before the insert is right, the one after it is wrong, and the TPP name survives because the block length happens to match (lines 49-55).
* The damage is exactly the shift. `customerId` is read from `tenantId`'s 4 bytes plus the low 4 bytes of the real value (lines 60-65).
* The header can't tell. The broken schema has the same id and version as the good one, and the same block length as version 0 (lines 70-72). Only discipline and tests catch this.
* SbeTool can transform a schema to an older version. `-Dsbe.schema.transform.version=107:0` drops `frequencyPerDay` and `redirectUri` and gives a 27-byte block (lines 77-81).
* But it keeps newer enum values: the transformed `ConsentStatus` still has `EXPIRED` (line 87).
* And in SBE 1.42.1 it loses the group's element size, reporting 0 instead of 34 (lines 94-95). That is why this module keeps a hand-written `consent-v0.xml` for the old consumer.

Overall, inserting, removing or retyping a field breaks old readers silently, so the only safe changes are additions at the end, each with its `sinceVersion`.
