package com.javanibble.audit;

import java.security.GeneralSecurityException;
import java.security.MessageDigest;
import java.util.Objects;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;

import org.agrona.DirectBuffer;

/**
 * Signs and checks a range of bytes in a buffer with HMAC-SHA256.
 * <p>
 * It works on the encoded message itself rather than on the domain object, so the signature covers exactly the
 * bytes that travel, header included. The 32-byte result is binary data, which the schema sends as a var data field
 * without a character encoding (Module 5.3).
 */
public final class AuditSigner {

    public static final int SIGNATURE_LENGTH = 32;

    private static final String ALGORITHM = "HmacSHA256";

    private final SecretKeySpec key;

    public AuditSigner(byte[] key) {
        Objects.requireNonNull(key, "key");
        if (key.length < 16) {
            throw new IllegalArgumentException("key must be at least 16 bytes: " + key.length);
        }
        this.key = new SecretKeySpec(key.clone(), ALGORITHM);
    }

    /** The HMAC of {@code length} bytes from {@code offset}. */
    public byte[] sign(DirectBuffer buffer, int offset, int length) {
        byte[] bytes = new byte[length];
        buffer.getBytes(offset, bytes);
        try {
            Mac mac = Mac.getInstance(ALGORITHM);
            mac.init(key);
            return mac.doFinal(bytes);
        } catch (GeneralSecurityException e) {
            throw new IllegalStateException("HmacSHA256 is not available", e);
        }
    }

    /** True if {@code signature} is the HMAC of the given bytes; compares in constant time. */
    public boolean verify(DirectBuffer buffer, int offset, int length, byte[] signature) {
        return MessageDigest.isEqual(sign(buffer, offset, length), signature);
    }
}
