package com.javanibble.audit;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Objects;
import java.util.SequencedMap;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.audit.sbe.AuditEventDecoder;
import com.javanibble.audit.sbe.AuditEventEncoder;
import com.javanibble.audit.sbe.MessageHeaderDecoder;
import com.javanibble.audit.sbe.MessageHeaderEncoder;
import com.javanibble.audit.sbe.Outcome;

/**
 * Converts {@link AuditEvent} values to and from signed SBE messages.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>Var data is written and read strictly in schema order: the attributes group, then actor, action and
 *       signature. Each getter moves the decoder past its field (Module 5.1).</li>
 *   <li>The signature covers every byte written before it. {@code limit()} tells where those bytes end, on the way
 *       out and on the way in (Module 5.3).</li>
 *   <li>The returned length is only known once the last var data field is written (Module 5.4).</li>
 * </ul>
 */
public final class AuditEventCodec {

    private final AuditSigner signer;
    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final AuditEventEncoder encoder = new AuditEventEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final AuditEventDecoder decoder = new AuditEventDecoder();

    public AuditEventCodec(AuditSigner signer) {
        this.signer = Objects.requireNonNull(signer, "signer");
    }

    /** Writes the signed event at {@code offset}; returns the number of bytes written. */
    public int encode(AuditEvent event, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(buffer, "buffer");

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .eventId(event.eventId())
            .occurredAtEpochMillis(event.occurredAt().toEpochMilli())
            .outcome(Outcome.valueOf(event.result().name()));

        AuditEventEncoder.AttributesEncoder attributes = encoder.attributesCount(event.attributes().size());
        event.attributes().forEach((key, value) -> attributes.next().key(key).value(value));

        encoder.actor(event.actor()).action(event.action());

        int signedLength = encoder.limit() - offset; // everything so far, header included
        byte[] signature = signer.sign(buffer, offset, signedLength);
        encoder.putSignature(signature, 0, signature.length);

        return encoder.limit() - offset;
    }

    /** Reads the event at {@code offset}, after checking its signature. */
    public AuditEvent decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);

        long eventId = decoder.eventId();
        Instant occurredAt = Instant.ofEpochMilli(decoder.occurredAtEpochMillis());
        Result result = Result.valueOf(decoder.outcome().name());

        SequencedMap<String, String> attributes = new LinkedHashMap<>();
        for (AuditEventDecoder.AttributesDecoder attribute : decoder.attributes()) {
            attributes.put(attribute.key(), attribute.value()); // key first: var data must be read in order
        }
        String actor = decoder.actor();
        String action = decoder.action();

        int signedLength = decoder.limit() - offset; // the decoder now stands at the signature
        byte[] signature = new byte[decoder.signatureLength()];
        decoder.getSignature(signature, 0, signature.length);
        if (!signer.verify(buffer, offset, signedLength, signature)) {
            throw new TamperedEventException(eventId);
        }

        return new AuditEvent(eventId, occurredAt, result, actor, action, attributes);
    }
}
