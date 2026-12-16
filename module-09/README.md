# Module 9: Code Generation Options

SbeTool takes system properties that change what it generates. This module turns on the Java options one per section: Agrona flyweight interfaces for generic code, DTOs for when convenience beats speed, the `@GroupOrder` annotation, a suffix for names that are Java keywords together with a separate package for shared types, and XInclude for splitting a schema across files.

## Table of Contents

- [Module 9: Code Generation Options](#module-9-code-generation-options)
  - [Table of Contents](#table-of-contents)
  - [The Domain: OAuth 2 Token Events](#the-domain-oauth-2-token-events)
    - [The generator options](#the-generator-options)
    - [Production classes](#production-classes)
    - [Test helpers](#test-helpers)
  - [Running the Module](#running-the-module)
  - [Sections](#sections)
    - [Section 1: Generated Interfaces](#section-1-generated-interfaces)
    - [Section 2: DTOs](#section-2-dtos)
    - [Section 3: The Group Order Annotation](#section-3-the-group-order-annotation)
    - [Section 4: Keywords and Type Packages](#section-4-keywords-and-type-packages)
    - [Section 5: XInclude](#section-5-xinclude)

## The Domain: OAuth 2 Token Events

The schema [`oauth-tokens.xml`](src/main/resources/sbe/oauth-tokens.xml) (schema id 109) declares two messages: `AccessTokenIssued`, with a field named `native` (a Java keyword), two groups (`scopes` and `audiences`) and a `subject`, and `TokenRevoked`. Its shared types (the header, the group dimension, a short ASCII string and `BooleanType`) live in [`common-types.xml`](src/main/resources/sbe/common-types.xml), which the main schema pulls in with `<xi:include>`.

| Behaviour | Rule | If the rule is broken |
| --- | --- | --- |
| Creating an `AccessToken` | At least one scope, and an expiry of a positive whole number of seconds | Throws `IllegalArgumentException` |
| `MessageRouter.register` | The decoder must belong to the router's schema | Throws `IllegalArgumentException` |
| `MessageRouter.route` | The header must name the router's schema and a registered template | Throws `IllegalArgumentException` |

### The generator options

The module's [`pom.xml`](pom.xml) passes these options to SbeTool (line 21):

| Option | Section | What it does |
| --- | --- | --- |
| `sbe.java.generate.interfaces=true` | 9.1 | Codecs implement Agrona's `MessageEncoderFlyweight`, `MessageDecoderFlyweight` and the composite interfaces |
| `sbe.java.generate.dtos=true` | 9.2 | Adds a plain mutable `...Dto` class per message, with lists for groups |
| `sbe.java.generate.group-order.annotation=true` | 9.3 | Annotates codecs with `@GroupOrder`, listing their groups in schema order |
| `sbe.keyword.append.token=_` | 9.4 | Renames a keyword such as `native` to `native_` |
| `sbe.types.package.override=true` | 9.4 | Honours the `package` attribute on `<types>` |
| `sbe.xinclude.aware=true` | 9.5 | Resolves `<xi:include>` before parsing |
| `sbe.validation.warnings.fatal=false` | 9.4 | A keyword name is always a validation warning, so this module lets warnings pass |

### Production classes

| Class | Purpose |
| --- | --- |
| [`AccessToken`](src/main/java/com/javanibble/oauth/AccessToken.java) | The issued token, with its kind, scopes and audiences |
| [`MessageRouter`](src/main/java/com/javanibble/oauth/MessageRouter.java) | Routes any message to a registered decoder, using only the generated interfaces |
| [`TokenDtoMapper`](src/main/java/com/javanibble/oauth/TokenDtoMapper.java) | Maps tokens to and from the generated DTO, and encodes and decodes through it |
| [`GroupOrders`](src/main/java/com/javanibble/oauth/GroupOrders.java) | Reads the `@GroupOrder` annotation of a codec |

### Test helpers

| Class | Purpose |
| --- | --- |
| [`SampleTokens`](src/test/java/com/javanibble/module_09/support/SampleTokens.java) | `mobileApp()`, a DPoP token with two scopes and one audience, and `newBuffer()` |

## Running the Module

Run these commands from the repository root.

| Goal | Command | Result |
| --- | --- | --- |
| Run the module | `mvn test -pl module-09` | 24 tests pass |
| Run one class | `mvn test -pl module-09 -Dtest=DtosTest` | 7 tests pass |
| Run one method | `mvn test -pl module-09 -Dtest=XIncludeTest#withoutXIncludeTheTypesAreMissing` | 1 test passes |

## Sections

Each section has its own package under [`src/test/java/com/javanibble/module_09`](src/test/java/com/javanibble/module_09).

### Section 1: Generated Interfaces

#### What You Will Learn

[`GeneratedInterfacesTest`](src/test/java/com/javanibble/module_09/section_01/GeneratedInterfacesTest.java) uses codecs generated with `sbe.java.generate.interfaces=true`. It builds on dispatching from Module 6.2. You'll learn:

* The codecs implement Agrona's flyweight interfaces. Message codecs are `MessageEncoderFlyweight` or `MessageDecoderFlyweight`, and the header is a `CompositeDecoderFlyweight` (lines 39-41).
* Generic code can read the ids. An array of encoders gives template ids 1 and 2 and schema id 109 through the interface alone (lines 46-49).
* One router serves every message. [`MessageRouter`](src/main/java/com/javanibble/oauth/MessageRouter.java) keeps decoders by template id (line 35) and wraps the right one with the header's block length and version (lines 41-47), so two different messages come back as the right decoders (lines 54-65 of the test).
* The interface can print and size any message. `describe` uses `appendTo` (line 52 of the router; lines 70-74 of the test), and `sbeDecodedLength()` is a default method that walks groups and var data (lines 87-91).
* An unknown template is refused, with the schema and template ids in the message (lines 79-82).

Overall, the interfaces let one piece of code handle every message of a schema without knowing their generated classes.

### Section 2: DTOs

#### What You Will Learn

[`DtosTest`](src/test/java/com/javanibble/module_09/section_02/DtosTest.java) uses the `AccessTokenIssuedDto` that `sbe.java.generate.dtos=true` adds. It builds on the flyweight codecs from earlier modules. You'll learn:

* A DTO is a plain mutable object. Its setters and getters hold values in fields, not in a buffer, and it prints itself (lines 39-48).
* Groups become lists. `scopes()` is a `List<ScopesDto>` (lines 53-56), which [`TokenDtoMapper`](src/main/java/com/javanibble/oauth/TokenDtoMapper.java) builds with streams (lines 41-50).
* A DTO knows its length. `encodeWithHeaderWith` returns the header plus `computeEncodedLength()`, and `bytesWithHeader` gives the same number of bytes (lines 61-66).
* `decodeFrom` needs the block length and version from the header, like a flyweight's `wrap` (lines 71-78).
* The bytes are ordinary SBE. A flyweight decoder reads what the DTO wrote (lines 83-89).
* DTOs have no value equality. Two DTOs with the same content are not equal, though their `toString` is (lines 94-98). Map them to records, as the mapper does (lines 103-107), when you need equality.

Overall, DTOs trade SBE's zero-copy speed for convenience: they allocate, but they are easy to build, inspect and pass around.

### Section 3: The Group Order Annotation

#### What You Will Learn

[`GroupOrderAnnotationTest`](src/test/java/com/javanibble/module_09/section_03/GroupOrderAnnotationTest.java) reads the `@GroupOrder` annotation that `sbe.java.generate.group-order.annotation=true` adds. It builds on group order from Module 4.3. You'll learn:

* The encoder lists its groups in schema order: `ScopesEncoder`, then `AudiencesEncoder` (lines 26-30).
* The decoder has it too. [`GroupOrders.of`](src/main/java/com/javanibble/oauth/GroupOrders.java) reads the annotation and returns the simple names (lines 25-26 of `GroupOrders`; line 35 of the test).
* A message without groups gets no annotation, and `GroupOrders.of` returns an empty list (lines 40-41).
* The annotation type lives in sbe-tool, in `uk.co.real_logic.sbe.codec.java`, so sbe-tool must be on the runtime classpath when this option is on (line 48).

Overall, `@GroupOrder` records the group order in the code itself, where tools and reflection can check it.

### Section 4: Keywords and Type Packages

#### What You Will Learn

[`KeywordsAndPackagesTest`](src/test/java/com/javanibble/module_09/section_04/KeywordsAndPackagesTest.java) looks at the field named `native` and at the shared types' package. You'll learn:

* A keyword gets a suffix. With `sbe.keyword.append.token=_`, the encoder has `native_` and no `native`, and so do the static helpers such as `native_Id()` (lines 34-35). Without the option, SbeTool stops with `IllegalStateException: Invalid property name='native'`.
* Even `toString` uses the suffixed name. The wire carries no names, so only Java code sees `native_` (lines 40-47).
* A keyword is always a validation warning, so this module sets `sbe.validation.warnings.fatal=false`. Module 10.5 shows the warning itself.
* Shared types can have their own package. `<types package="com.javanibble.oauth.sbe.common">` in `common-types.xml` (line 7) puts `BooleanType` and the header there, but only with `sbe.types.package.override=true` (lines 52-53 of the test).
* Messages and types without a `package` stay in the schema's package (lines 58-59).

Overall, the generator options adapt names and packages to Java without changing a single byte on the wire.

### Section 5: XInclude

#### What You Will Learn

[`XIncludeTest`](src/test/java/com/javanibble/module_09/section_05/XIncludeTest.java) parses `oauth-tokens.xml`, which includes `common-types.xml`, with SBE's own parser. It builds on Section 9.4. You'll learn:

* The parser follows includes only when asked. `ParserOptions` with `xIncludeAware(true)` resolves `href` against the schema's URL (lines 34-39).
* Included types are part of the schema. `BooleanType` from the included file and `TokenType` from the main file are both found (lines 44-48).
* Without XInclude the types are missing. The include element is ignored, and parsing fails at the first field that needs a shared type: `<field name="native"> could not find type: BooleanType` (lines 53-58).
* The build relied on it. `ShortAsciiEncodingDecoder` exists only because SbeTool ran with `sbe.xinclude.aware=true` (line 64).

Overall, XInclude lets several schemas share one file of common types, as long as every tool that reads them turns it on.
