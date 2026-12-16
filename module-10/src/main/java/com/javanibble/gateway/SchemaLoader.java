package com.javanibble.gateway;

import java.io.IOException;
import java.io.InputStream;
import java.util.Objects;

import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.xml.IrGenerator;
import uk.co.real_logic.sbe.xml.MessageSchema;
import uk.co.real_logic.sbe.xml.ParserOptions;
import uk.co.real_logic.sbe.xml.XmlSchemaParser;

/**
 * Turns an XML schema into SBE's intermediate representation, the {@link Ir}, at runtime.
 * <p>
 * This is the same two-step pipeline SbeTool runs at build time: {@link XmlSchemaParser} reads and checks the XML
 * into a {@link MessageSchema}, then {@link IrGenerator} flattens it into lists of tokens (Module 10.1). The options
 * are passed in rather than fixed, so Module 10.5 can show what {@code stopOnError} and {@code warningsFatal} change.
 */
public final class SchemaLoader {

    /** The gateway's schema on the classpath. */
    public static final String GATEWAY_SCHEMA = "sbe/payment-gateway.xml";

    /** The same schema as serialized IR, written by SbeTool during the build (Module 10.2). */
    public static final String GATEWAY_IR = "sbe/payment-gateway.sbeir";

    /** Stop at the first error and treat warnings as errors: the strictest choice for a gateway. */
    public static final ParserOptions STRICT = ParserOptions.builder()
            .stopOnError(true)
            .warningsFatal(true)
            .build();

    private SchemaLoader() {
    }

    /** Loads the gateway's own schema from the classpath. */
    public static Ir gatewayIr() {
        return fromClasspath(GATEWAY_SCHEMA);
    }

    /** Loads any schema on the classpath with the {@link #STRICT} options. */
    public static Ir fromClasspath(String resource) {
        Objects.requireNonNull(resource, "resource");
        try (InputStream xml = SchemaLoader.class.getClassLoader().getResourceAsStream(resource)) {
            if (xml == null) {
                throw new SchemaException("No schema on the classpath: " + resource, null);
            }
            return toIr(parse(xml, STRICT));
        } catch (IOException ex) {
            throw new SchemaException("Cannot read " + resource, ex);
        }
    }

    /** Step one: parse and check the XML. Every parser failure comes back as a {@link SchemaException}. */
    public static MessageSchema parse(InputStream xml, ParserOptions options) {
        Objects.requireNonNull(xml, "xml");
        Objects.requireNonNull(options, "options");
        try {
            return XmlSchemaParser.parse(xml, options);
        } catch (Exception ex) {
            throw new SchemaException("Invalid SBE schema: " + ex.getMessage(), ex);
        }
    }

    /** Step two: flatten the checked schema into tokens. */
    public static Ir toIr(MessageSchema schema) {
        return new IrGenerator().generate(Objects.requireNonNull(schema, "schema"));
    }
}
