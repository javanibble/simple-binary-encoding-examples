package com.javanibble.module_05.support;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.SequencedMap;

import org.agrona.ExpandableArrayBuffer;

import com.javanibble.audit.AuditEvent;
import com.javanibble.audit.AuditEventCodec;
import com.javanibble.audit.AuditSigner;
import com.javanibble.audit.Result;

/**
 * Sample audit events, a signer with a fixed test key, and buffers for the Module 5 tests.
 */
public final class SampleEvents {

    /** A fixed 32-byte test key. Never hard-code a real key. */
    public static final byte[] TEST_KEY = "module-05-test-key-not-a-secret!".getBytes(StandardCharsets.US_ASCII);

    private static final Instant AT = Instant.parse("2026-01-15T09:30:00Z");

    private SampleEvents() {
    }

    public static ExpandableArrayBuffer newBuffer() {
        return new ExpandableArrayBuffer(512);
    }

    public static AuditSigner signer() {
        return new AuditSigner(TEST_KEY);
    }

    public static AuditEventCodec codec() {
        return new AuditEventCodec(signer());
    }

    /** Jane approves payment 9001; the action text has non-ASCII characters (€ and é). */
    public static AuditEvent paymentApproved() {
        SequencedMap<String, String> attributes = new LinkedHashMap<>();
        attributes.put("paymentId", "9001");
        attributes.put("amount", "€1.250,50");
        return new AuditEvent(1L, AT, Result.SUCCESS, "user:jane", "Approved payment for café supplies", attributes);
    }

    /** A login refused for a locked account, with no attributes. */
    public static AuditEvent loginDenied() {
        return new AuditEvent(2L, AT.plusSeconds(60), Result.DENIED, "user:max", "Login refused: account locked",
            new LinkedHashMap<>());
    }
}
