package com.javanibble.gateway;

import static java.nio.charset.StandardCharsets.UTF_8;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.io.StringReader;
import java.net.URL;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.xml.XMLConstants;
import javax.xml.transform.stream.StreamSource;
import javax.xml.validation.SchemaFactory;
import javax.xml.validation.Validator;

import org.xml.sax.ErrorHandler;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import uk.co.real_logic.sbe.xml.ParserOptions;
import uk.co.real_logic.sbe.xml.XmlSchemaParser;

/**
 * Checks a schema before the gateway accepts it, in the two ways SBE offers (Module 10.5).
 * <p>
 * {@link #check} runs SBE's own rules and collects every error and warning the parser prints, by sending its error
 * stream to memory and turning {@code stopOnError} off. {@link #xsdProblems} checks the XML against the
 * {@code sbe.xsd} that ships inside sbe-tool. It uses its own {@link Validator} with an error handler because
 * {@code XmlSchemaParser.validate} only prints what the XSD rejects and never throws.
 */
public final class SchemaValidator {

    /** Where sbe-tool keeps its XSD. */
    public static final String XSD_RESOURCE = "fpl/sbe.xsd";

    private SchemaValidator() {
    }

    /** Parses the schema, collecting every problem instead of stopping at the first. */
    public static ValidationReport check(String xml, boolean warningsFatal) {
        Objects.requireNonNull(xml, "xml");
        ByteArrayOutputStream printed = new ByteArrayOutputStream();
        ParserOptions options = ParserOptions.builder()
                .stopOnError(false)
                .warningsFatal(warningsFatal)
                .errorPrintStream(new PrintStream(printed, true, UTF_8))
                .build();

        boolean accepted;
        String outcome;
        try {
            XmlSchemaParser.parse(new ByteArrayInputStream(xml.getBytes(UTF_8)), options);
            accepted = true;
            outcome = "accepted";
        } catch (Exception ex) {
            accepted = false;
            outcome = ex.getMessage();
        }
        return new ValidationReport(accepted, printed.toString(UTF_8).lines().toList(), outcome);
    }

    /** Every place the XML breaks sbe.xsd, as "line N: message"; empty when the XML is valid. */
    public static List<String> xsdProblems(String xml) {
        Objects.requireNonNull(xml, "xml");
        List<String> problems = new ArrayList<>();
        try {
            URL xsd = Objects.requireNonNull(XmlSchemaParser.class.getClassLoader().getResource(XSD_RESOURCE));
            Validator validator = SchemaFactory.newInstance(XMLConstants.W3C_XML_SCHEMA_NS_URI)
                    .newSchema(xsd)
                    .newValidator();
            validator.setErrorHandler(new Collector(problems));
            validator.validate(new StreamSource(new StringReader(xml)));
        } catch (SAXParseException ex) {
            // XML that is not even well formed: the handler has already recorded it
        } catch (SAXException | IOException ex) {
            throw new SchemaException("Cannot validate against sbe.xsd: " + ex.getMessage(), ex);
        }
        return List.copyOf(problems);
    }

    private record Collector(List<String> problems) implements ErrorHandler {

        @Override
        public void warning(SAXParseException ex) {
            add(ex);
        }

        @Override
        public void error(SAXParseException ex) {
            add(ex);
        }

        @Override
        public void fatalError(SAXParseException ex) {
            add(ex);
        }

        private void add(SAXParseException ex) {
            problems.add("line " + ex.getLineNumber() + ": " + ex.getMessage());
        }
    }
}
