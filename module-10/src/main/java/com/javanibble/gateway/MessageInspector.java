package com.javanibble.gateway;

import java.util.Comparator;
import java.util.List;
import java.util.Objects;

import org.agrona.DirectBuffer;
import uk.co.real_logic.sbe.ir.Ir;
import uk.co.real_logic.sbe.ir.Token;
import uk.co.real_logic.sbe.otf.OtfHeaderDecoder;
import uk.co.real_logic.sbe.otf.OtfMessageDecoder;

/**
 * Reads any message of a schema without generated code: the gateway's generic inspector.
 * <p>
 * The header is read with {@link OtfHeaderDecoder}, the template id picks the message's tokens from the {@link Ir},
 * and {@link OtfMessageDecoder} walks the buffer calling a {@link FieldCollector} (Module 10.3). The block length and
 * version come from the header, not from the IR, so a message written by a newer schema version still decodes. One
 * collector is reused, so an inspector is not thread-safe.
 */
public final class MessageInspector {

    private final Ir ir;
    private final OtfHeaderDecoder header;
    private final FieldCollector collector = new FieldCollector();

    public MessageInspector(Ir ir) {
        this.ir = Objects.requireNonNull(ir, "ir");
        this.header = new OtfHeaderDecoder(ir.headerStructure());
    }

    /** The message names this inspector understands, in template id order. */
    public List<String> messageNames() {
        return ir.messages().stream()
                .map(tokens -> tokens.getFirst())
                .sorted(Comparator.comparingLong(Token::id))
                .map(Token::name)
                .toList();
    }

    /** Decodes the message whose header starts at {@code offset}. */
    public InspectedMessage inspect(DirectBuffer buffer, int offset) {
        int blockLength = header.getBlockLength(buffer, offset);
        int templateId = header.getTemplateId(buffer, offset);
        int schemaId = header.getSchemaId(buffer, offset);
        int version = header.getSchemaVersion(buffer, offset);

        List<Token> tokens = schemaId == ir.id() ? ir.getMessage(templateId) : null;
        if (tokens == null) {
            throw new UnknownMessageException(schemaId, templateId);
        }

        collector.reset();
        int end = OtfMessageDecoder.decode(
                buffer, offset + header.encodedLength(), version, blockLength, tokens, collector);

        return new InspectedMessage(
                tokens.getFirst().name(), templateId, schemaId, version, end - offset, collector.fields());
    }
}
