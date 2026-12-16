package com.javanibble.module_09.section_05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.net.URL;
import java.nio.charset.StandardCharsets;

import org.junit.jupiter.api.Test;
import org.xml.sax.InputSource;
import uk.co.real_logic.sbe.xml.MessageSchema;
import uk.co.real_logic.sbe.xml.ParserOptions;
import uk.co.real_logic.sbe.xml.XmlSchemaParser;

import com.javanibble.oauth.sbe.common.ShortAsciiEncodingDecoder;

/**
 * Module 9.5 lab – splitting a schema with XInclude.
 * <ul>
 *   <li>{@code <xi:include href="common-types.xml"/>} pulls a {@code <types>} block from another file.</li>
 *   <li>The parser only follows it with {@code sbe.xinclude.aware=true} (or {@code xIncludeAware(true)}).</li>
 *   <li>The href is resolved against the schema's own location, so parse from a URL or file, not a bare stream.</li>
 *   <li>Without XInclude the include is silently ignored, and parsing fails at the first missing type.</li>
 * </ul>
 * Keep shared types in one file and include it from every schema that uses them.
 */
class XIncludeTest {

    private static final URL SCHEMA = XIncludeTest.class.getResource("/sbe/oauth-tokens.xml");

    private static MessageSchema parse(boolean xIncludeAware, PrintStream errors) throws Exception {
        ParserOptions options = new ParserOptions.Builder()
            .xIncludeAware(xIncludeAware)
            .stopOnError(true)
            .errorPrintStream(errors)
            .build();
        return XmlSchemaParser.parse(new InputSource(SCHEMA.toExternalForm()), options); // the URL is the base for href
    }

    @Test
    void theIncludedTypesArePartOfTheSchema() throws Exception {
        MessageSchema schema = parse(true, new PrintStream(new ByteArrayOutputStream()));

        assertThat(schema.getType("BooleanType")).isNotNull();       // from common-types.xml
        assertThat(schema.getType("TokenType")).isNotNull();         // from oauth-tokens.xml itself
        assertThat(schema.messages()).hasSize(2);
    }

    @Test
    void withoutXIncludeTheTypesAreMissing() {
        PrintStream quiet = new PrintStream(new ByteArrayOutputStream(), true, StandardCharsets.UTF_8);

        // The include element is ignored, so the first field that uses a shared type has no type.
        assertThatThrownBy(() -> parse(false, quiet))
            .isInstanceOf(IllegalArgumentException.class)
            .hasMessageEndingWith("<field name=\"native\"> could not find type: BooleanType");
    }

    @Test
    void theBuildUsedTheIncludedTypes() {
        // This class was generated from common-types.xml, which the build reached only through XInclude.
        assertThat(ShortAsciiEncodingDecoder.ENCODED_LENGTH).isEqualTo(-1); // var data composites have no fixed size
    }
}
