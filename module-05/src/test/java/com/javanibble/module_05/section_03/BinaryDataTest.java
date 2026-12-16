package com.javanibble.module_05.section_03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.lang.reflect.Method;
import java.util.Arrays;
import java.util.HexFormat;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.audit.AuditEventCodec;
import com.javanibble.audit.AuditSigner;
import com.javanibble.audit.TamperedEventException;
import com.javanibble.audit.sbe.AuditEventDecoder;
import com.javanibble.audit.sbe.AuditEventEncoder;
import com.javanibble.audit.sbe.MessageHeaderDecoder;
import com.javanibble.audit.sbe.MessageHeaderEncoder;
import com.javanibble.module_05.support.SampleEvents;

/**
 * Module 5.3 lab – binary var data carries bytes, not text.
 * <ul>
 *   <li>A var data type without {@code characterEncoding} gets only byte methods: put, get, wrap – no Strings.</li>
 *   <li>{@code limit()} is the position just after the last byte written or read; it marks "everything so far".</li>
 *   <li>The codec signs the bytes before the signature field and checks them again on decode.</li>
 * </ul>
 * Signing the encoded bytes (not the object) means any change on the wire is caught, header included.
 */
class BinaryDataTest {

    private final ExpandableArrayBuffer buffer = SampleEvents.newBuffer();
    private final AuditEventCodec codec = SampleEvents.codec();

    @Test
    void onlyByteMethodsForBinaryData() {
        boolean hasStringSetter = Arrays.stream(AuditEventEncoder.class.getMethods())
            .map(Method::getName)
            .anyMatch(name -> name.equals("signature"));

        assertThat(hasStringSetter).isFalse(); // compare: actor(String), action(String)
        assertThat(AuditEventEncoder.actionCharacterEncoding()).isEqualTo("UTF-8");
    }

    @Test
    void putAndGetBytes() {
        byte[] signature = HexFormat.of().parseHex("00ff10ab");
        AuditEventEncoder encoder = new AuditEventEncoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderEncoder());
        encoder.attributesCount(0);
        encoder.actor("user:jane").action("x").putSignature(signature, 0, signature.length);

        AuditEventDecoder decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        decoder.attributes();
        decoder.skipActor();
        decoder.skipAction();
        byte[] read = new byte[decoder.signatureLength()];
        decoder.getSignature(read, 0, read.length);

        assertThat(read).containsExactly(signature); // 0x00 and 0xff survive: no character conversion
    }

    @Test
    void theSignatureIsThirtyTwoBytes() {
        int written = codec.encode(SampleEvents.loginDenied(), buffer, 0);

        AuditEventDecoder decoder = new AuditEventDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());
        int beforeSignature = decoder.sbeDecodedLength() + MessageHeaderDecoder.ENCODED_LENGTH
            - AuditEventDecoder.signatureHeaderLength() - AuditSigner.SIGNATURE_LENGTH;

        assertThat(written - beforeSignature).isEqualTo(2 + 32); // uint16 length + the HMAC
    }

    @Test
    void anUntouchedMessageVerifies() {
        codec.encode(SampleEvents.paymentApproved(), buffer, 0);

        assertThat(codec.decode(buffer, 0)).isEqualTo(SampleEvents.paymentApproved());
    }

    @Test
    void aChangedByteIsDetected() {
        codec.encode(SampleEvents.paymentApproved(), buffer, 0);
        int outcomeAt = MessageHeaderEncoder.ENCODED_LENGTH + AuditEventEncoder.outcomeEncodingOffset();
        buffer.putByte(outcomeAt, (byte) 1); // SUCCESS → DENIED, still a valid message

        assertThatThrownBy(() -> codec.decode(buffer, 0))
            .isInstanceOf(TamperedEventException.class)
            .hasMessage("Signature check failed for audit event 1");
    }

    @Test
    void anotherKeyIsDetected() {
        codec.encode(SampleEvents.paymentApproved(), buffer, 0);
        AuditEventCodec otherKey = new AuditEventCodec(new AuditSigner(new byte[32]));

        assertThatThrownBy(() -> otherKey.decode(buffer, 0)).isInstanceOf(TamperedEventException.class);
    }
}
