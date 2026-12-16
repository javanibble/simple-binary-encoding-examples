package com.javanibble.oauth;

import java.util.HashMap;
import java.util.Map;
import java.util.Objects;

import org.agrona.DirectBuffer;
import org.agrona.sbe.MessageDecoderFlyweight;

import com.javanibble.oauth.sbe.common.MessageHeaderDecoder;

/**
 * Finds the right decoder for a message without knowing any message type at compile time.
 * <p>
 * It only works because the codecs were generated with {@code sbe.java.generate.interfaces=true}: every decoder
 * then implements Agrona's {@link MessageDecoderFlyweight}, which has a generic {@code wrap}, the template id and
 * {@code appendTo} (Module 9.1). Register one decoder per message type, then route any buffer.
 */
public final class MessageRouter {

    private final MessageHeaderDecoder header = new MessageHeaderDecoder();
    private final Map<Integer, MessageDecoderFlyweight> decoders = new HashMap<>();
    private final int schemaId;

    public MessageRouter(int schemaId) {
        this.schemaId = schemaId;
    }

    /** Adds a decoder; its own {@code sbeTemplateId()} says which messages it handles. */
    public MessageRouter register(MessageDecoderFlyweight decoder) {
        Objects.requireNonNull(decoder, "decoder");
        if (decoder.sbeSchemaId() != schemaId) {
            throw new IllegalArgumentException("decoder is for schema " + decoder.sbeSchemaId() + ", not " + schemaId);
        }
        decoders.put(decoder.sbeTemplateId(), decoder);
        return this;
    }

    /** Wraps and returns the registered decoder for the message at {@code offset}. */
    public MessageDecoderFlyweight route(DirectBuffer buffer, int offset) {
        header.wrap(buffer, offset);
        MessageDecoderFlyweight decoder = decoders.get(header.templateId());
        if (header.schemaId() != schemaId || decoder == null) {
            throw new IllegalArgumentException(
                "no decoder for schemaId=" + header.schemaId() + ", templateId=" + header.templateId());
        }
        return decoder.wrap(buffer, offset + MessageHeaderDecoder.ENCODED_LENGTH, header.blockLength(), header.version());
    }

    /** One log line for any registered message type. */
    public String describe(DirectBuffer buffer, int offset) {
        return route(buffer, offset).appendTo(new StringBuilder()).toString();
    }
}
