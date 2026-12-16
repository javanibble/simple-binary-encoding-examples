package com.javanibble.gateway;

import java.util.Objects;

import org.agrona.DirectBuffer;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.json.JsonPrinter;
import uk.co.real_logic.sbe.otf.OtfHeaderDecoder;

/**
 * Shows any message of a schema as JSON, for logs and the gateway's debug endpoint.
 * <p>
 * SBE's {@link JsonPrinter} does the work (Module 10.4). It checks the schema id but not the template id, so an
 * unknown template ends in a {@code NullPointerException}; this view checks the template first and throws
 * {@link UnknownMessageException} instead.
 */
public final class JsonView {

    private final Ir ir;
    private final OtfHeaderDecoder header;
    private final JsonPrinter printer;

    public JsonView(Ir ir) {
        this.ir = Objects.requireNonNull(ir, "ir");
        this.header = new OtfHeaderDecoder(ir.headerStructure());
        this.printer = new JsonPrinter(ir);
    }

    /** The message whose header starts at {@code offset}, as JSON. */
    public String toJson(DirectBuffer buffer, int offset) {
        int templateId = header.getTemplateId(buffer, offset);
        int schemaId = header.getSchemaId(buffer, offset);
        if (schemaId != ir.id() || ir.getMessage(templateId) == null) {
            throw new UnknownMessageException(schemaId, templateId);
        }

        StringBuilder json = new StringBuilder();
        printer.print(json, buffer, offset);
        return json.toString();
    }
}
