# Java Binary Messaging with Simple Binary Encoding

![Java](https://img.shields.io/badge/Java-26-orange)
![SBE](https://img.shields.io/badge/SBE-1.42.1-blue)
![Maven](https://img.shields.io/badge/Maven-3.9-C71A36)
![License: MIT](https://img.shields.io/badge/License-MIT-green)

Simple Binary Encoding (SBE) is the FIX Trading Community's standard for encoding messages in a fixed binary layout. It was designed for low-latency trading, where every copy and every allocation counts. You describe your messages in an XML schema, and SBE's tool generates flyweight encoders and decoders that read and write fields directly in a buffer, without building objects. This project uses Real Logic's Java implementation together with its buffer library, Agrona.

The course has 11 modules, from a first encoded message to memory-mapped journals and allocation-free hot paths. Every concept is a JUnit test you can run, read and change, and each module has its own small banking, payments or identity domain: account balances, card authorisations, credit transfers, consents, OAuth tokens, a ledger and more. Modules share no code, so you can start with any one of them.

## Table of Contents

- [Java Binary Messaging with Simple Binary Encoding](#java-binary-messaging-with-simple-binary-encoding)
  - [Table of Contents](#table-of-contents)
  - [Getting Started](#getting-started)
  - [Course Modules](#course-modules)
  - [Running Tests](#running-tests)
  - [Deliberately Failing Tests](#deliberately-failing-tests)
  - [Technology Stack](#technology-stack)
  - [Resources](#resources)
  - [License](#license)

## Getting Started

Prerequisites:

- JDK 26
- Maven 3.9 or later

Nothing else needs installing. Each module generates its SBE codecs from its schema in `generate-sources`, so there's no separate code-generation step.

```bash
git clone https://github.com/javanibble/simple-binary-encoding-examples.git
cd simple-binary-encoding-examples
mvn test
```

The build ends with `BUILD SUCCESS` and 310 passing tests.

Agrona uses `jdk.internal.misc` and needs `--add-exports java.base/jdk.internal.misc=ALL-UNNAMED` on recent JDKs. The parent POM passes it to both the code generator and the tests through the `agrona.jvm.options` property, so `mvn test` works as is. Add the same option if you run a test from your IDE and it fails to start.

## Course Modules

| Module | Level | Topics | Domain under test |
| --- | --- | --- | --- |
| [Module 1: Foundations](module-01) | Beginner | Your first message, flyweights and buffers, the message header, wire layout, reading SBE failures | Account balances |
| [Module 2: Primitive Types and Fields](module-02) | Beginner | Primitive types, optional fields and null values, constant fields, fixed-length strings, custom types and metadata | Card authorisations |
| [Module 3: Composites, Enums and Sets](module-03) | Beginner | Composite types, decimals, timestamps and dates, enums, sets, refs and nested composites | Credit transfers |
| [Module 4: Repeating Groups](module-04) | Intermediate | Repeating groups, nested groups, encoding order, group dimensions | Account statements |
| [Module 5: Variable-Length Data](module-05) | Intermediate | Variable-length strings, ways to read var data, binary data, var data in groups | Signed audit events |
| [Module 6: Multiple Messages and Framing](module-06) | Intermediate | Many messages in one schema, dispatching on the header, streams of messages, logging messages | Identity events |
| [Module 7: Schema Evolution](module-07) | Intermediate | Adding fields with `sinceVersion`, old decoders reading new messages, evolving groups and var data, enum and set evolution, breaking changes | Open-banking consents |
| [Module 8: Safe Flyweight Usage](module-08) | Advanced | Encoding and decoding order checks, reading precedence failures, flyweight pitfalls | Payment batches |
| [Module 9: Code Generation Options](module-09) | Advanced | Generated interfaces, DTOs, the group order annotation, keywords and type packages, XInclude | OAuth 2 token events |
| [Module 10: IR, OTF and JSON](module-10) | Advanced | The intermediate representation, serialized IR, on-the-fly decoding, JSON printing, schema validation | A gateway message inspector |
| [Module 11: Buffers and Performance](module-11) | Advanced | Byte order, off-heap buffers and NIO channels, a memory-mapped journal, an allocation-free hot path | A ledger journal |

## Running Tests

| Goal | Command |
| --- | --- |
| Run all tests | `mvn test` |
| Run one module | `mvn test -pl module-04` |
| Run one class | `mvn test -pl module-04 -Dtest=RepeatingGroupsTest` |
| Run one method | `mvn test -pl module-11 -Dtest=AllocationFreeTest#replayingIntoABalanceSheetAllocatesNothing` |

Each module's README lists its sections, what each one teaches and its exact test counts.

## Deliberately Failing Tests

Some tests fail on purpose, so you can read the failure messages SBE and Agrona produce. They're tagged `expected-failure-tests` and excluded by default. Run one class with:

```bash
mvn test -pl module-01 -Dtest=SbeFailuresDemoTest -DexcludedGroups=none
```

| Class | Module | What it shows |
| --- | --- | --- |
| [`SbeFailuresDemoTest`](module-01/src/test/java/com/javanibble/module_01/section_05/SbeFailuresDemoTest.java) | 1.5 | A buffer that is too small, a wrong template id, a foreign schema, and a decode from the wrong offset that SBE doesn't notice (4 tests) |
| [`PrecedenceFailuresDemoTest`](module-08/src/test/java/com/javanibble/module_08/section_03/PrecedenceFailuresDemoTest.java) | 8.3 | Field access order violations caught by the precedence checks (5 tests) |

## Technology Stack

| Tool | Version | Used for | Scope |
| --- | --- | --- | --- |
| Java | 26 | Language and runtime | All modules |
| Simple Binary Encoding (`sbe-tool`) | 1.42.1 | Code generation, IR, OTF decoding and JSON printing | All modules |
| Agrona | 2.7.2 | Direct buffers and primitive collections | All modules |
| JUnit | 6.1.3 | Test framework | Test |
| AssertJ | 3.27.7 | Fluent assertions | Test |
| Maven | 3.9 | Build | Build |
| exec-maven-plugin | 3.8.0 | Runs `SbeTool` during `generate-sources` | Build |
| build-helper-maven-plugin | 3.9.0 | Adds the generated codecs to the source path | Build |
| maven-compiler-plugin | 3.16.0 | Compiles with `--release 26` | Build |
| maven-surefire-plugin | 3.7.0 | Runs the tests | Build |

## Resources

- [Simple Binary Encoding on GitHub](https://github.com/aeron-io/simple-binary-encoding)
- [SBE Wiki](https://github.com/aeron-io/simple-binary-encoding/wiki)
- [FIX Simple Binary Encoding specification](https://www.fixtrading.org/standards/sbe/)
- [Agrona on GitHub](https://github.com/aeron-io/agrona)
- [JUnit User Guide](https://docs.junit.org/current/user-guide/)
- [AssertJ Documentation](https://assertj.github.io/doc/)
- [Apache Maven](https://maven.apache.org/)

## License

This project is licensed under the MIT License. See [LICENSE](LICENSE).
