# Module 10: IR, OTF and JSON

Every SBE tool starts from the same thing: the intermediate representation (IR), a flat list of tokens built from the XML schema. This module works with the IR directly. You inspect its tokens, save and load it as serialized IR, decode any message on the fly without generated code, print messages as JSON, and check schemas with SBE's parser options and its XSD. Together they build a generic message inspector of the kind an API gateway or a debugging tool needs.

## Table of Contents

- [Module 10: IR, OTF and JSON](#module-10-ir-otf-and-json)
  - [Table of Contents](#table-of-contents)
  - [The Domain: A Gateway Message Inspector](#the-domain-a-gateway-message-inspector)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: The Intermediate Representation](#section-1-the-intermediate-representation)
    - [Section 2: Serialized IR](#section-2-serialized-ir)
    - [Section 3: On-the-Fly Decoding](#section-3-on-the-fly-decoding)
    - [Section 4: JSON Printing](#section-4-json-printing)
    - [Section 5: Schema Validation](#section-5-schema-validation)

## The Domain: A Gateway Message Inspector

The schema [`payment-gateway.xml`](src/main/resources/sbe/payment-gateway.xml) (schema id 110) declares `PaymentRequested`, which uses nearly every SBE feature (a composite with a constant, an enum, a char array, a set, a group and two var data fields), and the small `PaymentSettled`. The gateway classes read these messages only through the IR. The generated encoders are used only by the tests, to write sample messages.

The module's [`pom.xml`](pom.xml) also runs SbeTool with `-Dsbe.generate.stubs=false -Dsbe.generate.ir=true` in `process-resources`, which writes `payment-gateway.sbeir` next to the XML on the classpath.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Loading a schema | `SchemaLoader` parses with `stopOnError` and `warningsFatal` on | Throws `SchemaException`, with the parser's exception as the cause |
| Loading serialized IR | The bytes must be an SBE IR frame | Throws `SchemaException` |
| `MessageInspector.inspect`, `JsonView.toJson` | The header must name the IR's schema and one of its templates | Throws `UnknownMessageException` |
| `SchemaValidator.check` | Collects every error and warning instead of stopping at the first | Returns a `ValidationReport` |

### Production classes

| Class | Purpose |
| --- | --- |
| [`SchemaLoader`](src/main/java/com/javanibble/gateway/SchemaLoader.java) | XML to `MessageSchema` to `Ir`, the same pipeline SbeTool runs |
| [`IrFiles`](src/main/java/com/javanibble/gateway/IrFiles.java) | Writes and reads serialized IR as files, buffers and classpath resources |
| [`FieldCollector`](src/main/java/com/javanibble/gateway/FieldCollector.java) | A `TokenListener` that records every value as text under a path such as `splits[0].accountId` |
| [`MessageInspector`](src/main/java/com/javanibble/gateway/MessageInspector.java) | Reads the header, picks the message's tokens and decodes on the fly |
| [`InspectedMessage`](src/main/java/com/javanibble/gateway/InspectedMessage.java) | What the inspector saw: name, ids, version, length and values in wire order |
| [`JsonView`](src/main/java/com/javanibble/gateway/JsonView.java) | `JsonPrinter` with a template-id check in front |
| [`SchemaValidator`](src/main/java/com/javanibble/gateway/SchemaValidator.java), [`ValidationReport`](src/main/java/com/javanibble/gateway/ValidationReport.java) | SBE's own rules with every message collected, and a real XSD check |
| [`SchemaException`](src/main/java/com/javanibble/gateway/SchemaException.java), [`UnknownMessageException`](src/main/java/com/javanibble/gateway/UnknownMessageException.java) | The gateway's two failures |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SamplePayments`](src/test/java/com/javanibble/module_10/support/SamplePayments.java) | Writes a 76-byte `PaymentRequested` (19.99 EUR split 70/30) and a 24-byte `PaymentSettled` with the generated encoders |
| [`GatewaySchemas`](src/test/java/com/javanibble/module_10/support/GatewaySchemas.java) | The schema as text, and `xmlWith(target, replacement)` for broken copies |
| [`TokenLookup`](src/test/java/com/javanibble/module_10/support/TokenLookup.java) | Finds a token by signal and name |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-10` | 43 tests pass |
| Run one class | `mvn test -pl module-10 -Dtest=OnTheFlyDecodingTest` | 8 tests pass |
| Run one method | `mvn test -pl module-10 -Dtest=SchemaValidationTest#xmlSchemaParserValidateOnlyPrintsWhatTheXsdRejects` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_10`](src/test/java/com/javanibble/module_10).

### Section 1: The Intermediate Representation

#### What You Will Learn

[`IntermediateRepresentationTest`](src/test/java/com/javanibble/module_10/section_01/IntermediateRepresentationTest.java) walks the IR that [`SchemaLoader`](src/main/java/com/javanibble/gateway/SchemaLoader.java) builds at runtime: `XmlSchemaParser` checks the XML (line 60 of `SchemaLoader`) and `IrGenerator` flattens it (line 68). It builds on the wire layout from Module 1.4. You'll learn:

* The IR carries the schema's identity: id, version, semantic version, package, byte order and description (lines 36-41).
* A message is one flat list of tokens. It begins with `BEGIN_MESSAGE` and ends with `END_MESSAGE`, and the first token's `componentTokenCount()` spans all 52 (lines 46-53).
* The `BEGIN_MESSAGE` token holds the block length, the same 24 as the generated `BLOCK_LENGTH` (lines 58-62).
* A field is a `BEGIN_FIELD` token followed by its type. `currency` has id 3, offset 16 and length 1, and the next token is the `Currency` enum on a `uint8` (lines 67-77).
* `componentTokenCount()` jumps over a whole field. Walking with it lists the five block fields and stops at the first group (lines 82-92).
* Constants are in the IR, not on the wire. `exponent` is a constant encoding of length 0 whose value is -2 (lines 97-101).
* Var data has no fixed length. Its data token reports `Token.VARIABLE_LENGTH` and carries the character encoding (lines 106-111).
* The header and the named types are described separately: `headerStructure()` gives the 8-byte header, and `getType("Currency")` lists its valid values (lines 116-132).

Overall, the IR is the schema flattened into tokens that hold every name, id, offset and length, which is all a decoder needs.

### Section 2: Serialized IR

#### What You Will Learn

[`SerializedIrTest`](src/test/java/com/javanibble/module_10/section_02/SerializedIrTest.java) saves and loads the IR with [`IrFiles`](src/main/java/com/javanibble/gateway/IrFiles.java). It builds on Section 10.1. You'll learn:

* SbeTool can write serialized IR during the build. With `sbe.generate.ir=true` it writes `payment-gateway.sbeir`, which loads from the classpath (lines 38-42).
* `IrEncoder` and `IrDecoder` round-trip through a file. Every token's signal, name, id, offset and length survives (lines 47-54). `IrFiles.write` returns the bytes written (lines 30-31 of `IrFiles`).
* A buffer works as well as a file (lines 59-65).
* The schema's description isn't serialized. It comes back `null`, while message descriptions, which live in tokens, survive (lines 70-75).
* Serialized IR decodes exactly like the XML. Two inspectors, one from each, give equal results (lines 80-87).
* A file that isn't IR is rejected at its first check, with `Unknown SBE version: 134678021` as the root cause (lines 92-98).

Overall, serialized IR is the schema in SBE's own compact format; a tool can ship it and skip XML parsing altogether.

### Section 3: On-the-Fly Decoding

#### What You Will Learn

[`OnTheFlyDecodingTest`](src/test/java/com/javanibble/module_10/section_03/OnTheFlyDecodingTest.java) reads messages with [`MessageInspector`](src/main/java/com/javanibble/gateway/MessageInspector.java), which uses no generated code. It builds on Sections 10.1 and 10.2. You'll learn:

* `OtfHeaderDecoder` reads the header with nothing but the IR (lines 38-44).
* The inspector reads the header, picks the message's tokens by template id, and calls `OtfMessageDecoder.decode` with the header's block length and version (lines 43-55 of `MessageInspector`).
* Values arrive in wire order: block fields, then the group with its count and elements, then var data (lines 51-58).
* Composites, enums and sets become text. The constant exponent comes from the IR, the enum value is matched to its name, and the set lists its chosen choices (lines 65-71).
* Groups and var data follow the block. Var data without a `characterEncoding` is shown as hex (lines 78-84).
* The decoder reads exactly what the encoder wrote, 76 bytes (lines 89-93).
* One inspector reads every message of the schema (lines 98-105).
* OTF trusts the buffer. An unknown currency is shown as `UNKNOWN(9)`, while the generated decoder throws `Unknown value: 9` (lines 110-118). The inspector still refuses a template its IR doesn't know (lines 123-128).

[`TokenListenerTest`](src/test/java/com/javanibble/module_10/section_03/TokenListenerTest.java) writes small `TokenListener`s of its own, as [`FieldCollector`](src/main/java/com/javanibble/gateway/FieldCollector.java) does for the gateway. You'll learn:

* `AbstractTokenListener` does nothing by default, so you override only what you need. Two group callbacks record `splits x2`, `splits[0]` and `splits[1]` (lines 40-55).
* `onEncoding` gives you the buffer, the index and the type's encoding, and `Types.getLong` reads the value. A listener totals the split basis points to 10000 without generated code (lines 59-72).
* `decode` returns the offset just after the message, so you can walk a stream of messages (lines 77-82).
* The field token names the field; the type token names its type. `paymentId` is a `uint64` at offset 0 of the block (lines 87-97). Inside a composite the member's own token holds the name, which is why `FieldCollector` tracks how deep it is (lines 120-121 of `FieldCollector`).
* The test reads the header with `OtfHeaderDecoder` too, so the block length and version come from the message (lines 100-105).

Overall, on-the-fly decoding walks the IR's tokens over the buffer and tells a listener what it finds, so one piece of code can read every message of any schema.

### Section 4: JSON Printing

#### What You Will Learn

[`JsonPrintingTest`](src/test/java/com/javanibble/module_10/section_04/JsonPrintingTest.java) prints messages with SBE's `JsonPrinter`, wrapped in [`JsonView`](src/main/java/com/javanibble/gateway/JsonView.java). It builds on Section 10.3, because `JsonPrinter` is an OTF decoder with a JSON-writing listener. You'll learn:

* A flat message prints as indented JSON (lines 36-44).
* Enums and char arrays print as text (lines 49-55).
* Sets print every choice, true or false, and constants print their value from the IR (lines 60-66).
* Groups print as arrays, text var data as a string and binary var data as hex (lines 71-79).
* The `ByteBuffer` form reads from index 0 and gives the same JSON (lines 84-90).
* `JsonPrinter` checks the schema id: `Required schema id 110 but was 99` (lines 95-100).
* It doesn't check the template id. An unknown template ends in a `NullPointerException`, so `JsonView` checks first (lines 31-35 of `JsonView`) and throws `UnknownMessageException` instead (lines 105-113 of the test).

Overall, `JsonPrinter` turns any SBE message into readable JSON from the IR alone; guard it against templates the IR doesn't know.

### Section 5: Schema Validation

#### What You Will Learn

[`SchemaValidationTest`](src/test/java/com/javanibble/module_10/section_05/SchemaValidationTest.java) breaks the gateway schema in small ways and runs each check SBE offers through [`SchemaValidator`](src/main/java/com/javanibble/gateway/SchemaValidator.java). It builds on the parser from Section 10.1. You'll learn:

* The gateway schema passes everything: SBE's rules with warnings fatal, and the XSD (lines 48-54).
* An unknown type is an error. With `stopOnError` off, the parser prints `ERROR: ...` and then fails with `had 1 error` (lines 59-65). `SchemaValidator.check` captures those lines by giving the parser its own `errorPrintStream` (lines 46-50 of `SchemaValidator`).
* With `stopOnError` on, the first error throws an `IllegalArgumentException` (lines 70-76).
* A keyword as a name is only a warning, one for each language whose keyword it is (lines 81-88). With `warningsFatal`, the same schema is rejected with `had 4 warnings` (lines 93-98).
* Some problems are thrown at once, whatever the options. A field with no id fails immediately and prints nothing (lines 103-110).
* The XSD checks the shape of the XML, such as `'twenty'` as an id (lines 115-120), but can't see what a name refers to: an unknown type passes it (lines 125-128).
* `XmlSchemaParser.validate` only prints what the XSD rejects. It throws nothing for an invalid id; the errors go to `System.err` (lines 133-150). That is why `SchemaValidator.xsdProblems` uses its own `Validator` with an error handler (lines 71-75 of `SchemaValidator`).

Overall, SBE's parser checks meaning and the XSD checks structure; use both, and make warnings fatal so problems are caught before code is generated.
