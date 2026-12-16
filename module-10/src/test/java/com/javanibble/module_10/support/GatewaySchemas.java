package com.javanibble.module_10.support;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;

import com.javanibble.gateway.SchemaLoader;

/**
 * The gateway schema as text, and broken copies of it for the validation lessons (Module 10.5).
 */
public final class GatewaySchemas {

    private GatewaySchemas() {
    }

    /** The XML of {@code payment-gateway.xml}, exactly as it is on the classpath. */
    public static String xml() {
        try (InputStream in = GatewaySchemas.class.getClassLoader().getResourceAsStream(SchemaLoader.GATEWAY_SCHEMA)) {
            return new String(in.readAllBytes(), StandardCharsets.UTF_8);
        } catch (IOException ex) {
            throw new UncheckedIOException(ex);
        }
    }

    /** The gateway XML with one piece of text replaced; fails if the text is not there, so a typo cannot pass. */
    public static String xmlWith(String target, String replacement) {
        String xml = xml();
        if (!xml.contains(target)) {
            throw new IllegalArgumentException("Not in the schema: " + target);
        }
        return xml.replace(target, replacement);
    }
}
