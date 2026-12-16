package com.javanibble.module_10.section_05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import uk.co.real_logic.sbe.xml.ParserOptions;
import uk.co.real_logic.sbe.xml.XmlSchemaParser;

import com.javanibble.gateway.SchemaException;
import com.javanibble.gateway.SchemaLoader;
import com.javanibble.gateway.SchemaValidator;
import com.javanibble.gateway.ValidationReport;
import com.javanibble.module_10.support.GatewaySchemas;

/**
 * Module 10.5 lab – how a schema gets checked: SBE's own rules, its options, and the XSD.
 * <ul>
 *   <li>Errors (an unknown type) always reject a schema; warnings (a keyword as a name) only with
 *       {@code warningsFatal}.</li>
 *   <li>{@code stopOnError} throws at the first problem; without it the parser prints them all, then fails with
 *       "had N errors".</li>
 *   <li>Some problems, such as a missing id, are thrown at once whatever the options.</li>
 *   <li>The XSD checks the XML's shape, not what the names refer to; and {@code XmlSchemaParser.validate} only
 *       prints what it finds.</li>
 * </ul>
 * In a build, keep {@code sbe.validation.warnings.fatal=true} so a name that breaks another language fails early.
 */
class SchemaValidationTest {

    private static final String UNKNOWN_TYPE = "type=\"MerchantKode\"";
    private static final String UNKNOWN_TYPE_ERROR =
            "at <sbe:message name=\"PaymentRequested\"> <field name=\"merchant\"> could not find type: MerchantKode";

    @Test
    void theGatewaySchemaPassesEveryCheck() {
        String xml = GatewaySchemas.xml();

        ValidationReport report = SchemaValidator.check(xml, true);

        assertThat(report.accepted()).isTrue();
        assertThat(report.messages()).isEmpty();
        assertThat(SchemaValidator.xsdProblems(xml)).isEmpty();
    }

    @Test
    void anUnknownTypeIsAnError() {
        String xml = GatewaySchemas.xmlWith("type=\"MerchantCode\"", UNKNOWN_TYPE);

        ValidationReport report = SchemaValidator.check(xml, false);

        assertThat(report.accepted()).isFalse();
        assertThat(report.messages()).containsExactly("ERROR: " + UNKNOWN_TYPE_ERROR);
        assertThat(report.outcome()).isEqualTo("had 1 error");
    }

    @Test
    void stopOnErrorThrowsAtTheFirstError() {
        String xml = GatewaySchemas.xmlWith("type=\"MerchantCode\"", UNKNOWN_TYPE);
        InputStream in = new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8));

        assertThatThrownBy(() -> SchemaLoader.parse(in, SchemaLoader.STRICT))
                .isInstanceOf(SchemaException.class)
                .hasRootCauseInstanceOf(IllegalArgumentException.class)
                .hasRootCauseMessage(UNKNOWN_TYPE_ERROR);
    }

    @Test
    void aKeywordAsANameIsOnlyAWarning() {
        String xml = GatewaySchemas.xmlWith("name=\"basisPoints\"", "name=\"int\"");

        ValidationReport report = SchemaValidator.check(xml, false);

        assertThat(report.accepted()).isTrue();
        // one warning for each language whose keyword it is
        assertThat(report.messages()).hasSize(4)
                .contains("WARNING: at <group name=\"splits\"> <field name=\"int\"> name is not valid for Java: int");
    }

    @Test
    void warningsFatalTurnsWarningsIntoARejection() {
        String xml = GatewaySchemas.xmlWith("name=\"basisPoints\"", "name=\"int\"");

        ValidationReport report = SchemaValidator.check(xml, true);

        assertThat(report.accepted()).isFalse();
        assertThat(report.outcome()).isEqualTo("had 4 warnings");
    }

    @Test
    void someProblemsAreThrownAtOnceWhateverTheOptions() {
        String xml = GatewaySchemas.xmlWith(
                "<field name=\"paymentId\" id=\"1\" type=\"uint64\"/>", "<field name=\"paymentId\" type=\"uint64\"/>");

        ValidationReport report = SchemaValidator.check(xml, false);

        assertThat(report.accepted()).isFalse();
        assertThat(report.messages()).isEmpty();  // nothing printed: it was thrown, not reported
        assertThat(report.outcome()).isEqualTo("element 'field' has missing attribute: id");
    }

    @Test
    void theXsdChecksTheShapeOfTheXml() {
        String xml = GatewaySchemas.xmlWith("<data name=\"reference\" id=\"20\"", "<data name=\"reference\" id=\"twenty\"");

        assertThat(SchemaValidator.xsdProblems(xml))
                .anySatisfy(problem -> assertThat(problem).contains("'twenty' is not a valid value for 'integer'"));
        // SBE's parser fails too, but with a bare NumberFormatException message
        assertThat(SchemaValidator.check(xml, false).outcome()).isEqualTo("For input string: \"twenty\"");
    }

    @Test
    void theXsdCannotSeeWhatANameRefersTo() {
        String xml = GatewaySchemas.xmlWith("type=\"MerchantCode\"", UNKNOWN_TYPE);

        assertThat(SchemaValidator.xsdProblems(xml)).isEmpty();
        assertThat(SchemaValidator.check(xml, false).accepted()).isFalse();
    }

    @Test
    void xmlSchemaParserValidateOnlyPrintsWhatTheXsdRejects(@TempDir Path dir) throws IOException {
        Path xsd = dir.resolve("sbe.xsd");
        try (InputStream in = XmlSchemaParser.class.getClassLoader().getResourceAsStream(SchemaValidator.XSD_RESOURCE)) {
            Files.copy(in, xsd);
        }
        String xml = GatewaySchemas.xmlWith("<data name=\"reference\" id=\"20\"", "<data name=\"reference\" id=\"twenty\"");
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        PrintStream originalErr = System.err;

        System.setErr(new PrintStream(printed, true, StandardCharsets.UTF_8));
        try {
            assertThatCode(() -> XmlSchemaParser.validate(xsd.toString(),
                    new ByteArrayInputStream(xml.getBytes(StandardCharsets.UTF_8)), ParserOptions.DEFAULT))
                    .doesNotThrowAnyException();
        } finally {
            System.setErr(originalErr);
        }

        assertThat(printed.toString(StandardCharsets.UTF_8)).contains("'twenty' is not a valid value for 'integer'");
    }
}
