package com.javanibble.accounts;

import java.time.Instant;
import java.util.Objects;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.accounts.sbe.AccountBalanceDecoder;
import com.javanibble.accounts.sbe.AccountBalanceEncoder;
import com.javanibble.accounts.sbe.MessageHeaderDecoder;
import com.javanibble.accounts.sbe.MessageHeaderEncoder;

/**
 * Converts {@link AccountBalance} values to and from SBE messages, using the codecs SbeTool generates from
 * {@code account-balance.xml}.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>It holds one encoder and one decoder and re-wraps them for every message, which is how flyweights are
 *       meant to be used (Module 1.2). The price is that one instance is not thread-safe.</li>
 *   <li>It always writes the message header and checks it on the way back, refusing foreign messages with an
 *       {@link UnexpectedMessageException} (Module 1.3).</li>
 *   <li>{@link #encode} returns the number of bytes written, the only length SBE gives you (Module 1.4).</li>
 * </ul>
 */
public final class BalanceCodec {

    /** Header (8 bytes) plus the four 8-byte fields. */
    public static final int ENCODED_LENGTH = MessageHeaderEncoder.ENCODED_LENGTH + AccountBalanceEncoder.BLOCK_LENGTH;

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final AccountBalanceEncoder encoder = new AccountBalanceEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final AccountBalanceDecoder decoder = new AccountBalanceDecoder();

    /** Writes the header and the balance at {@code offset}; returns the number of bytes written. */
    public int encode(AccountBalance balance, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(balance, "balance");
        Objects.requireNonNull(buffer, "buffer");

        encoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
            .accountId(balance.accountId())
            .balanceCents(balance.balanceCents())
            .overdraftLimitCents(balance.overdraftLimitCents())
            .asOfEpochMillis(balance.asOf().toEpochMilli());

        return MessageHeaderEncoder.ENCODED_LENGTH + encoder.encodedLength();
    }

    /** Reads the message at {@code offset}, after checking that its header names this schema and message. */
    public AccountBalance decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");

        headerDecoder.wrap(buffer, offset);
        if (headerDecoder.schemaId() != AccountBalanceDecoder.SCHEMA_ID
            || headerDecoder.templateId() != AccountBalanceDecoder.TEMPLATE_ID) {
            throw new UnexpectedMessageException(headerDecoder.schemaId(), headerDecoder.templateId());
        }

        decoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
        return new AccountBalance(
            decoder.accountId(),
            decoder.balanceCents(),
            decoder.overdraftLimitCents(),
            Instant.ofEpochMilli(decoder.asOfEpochMillis()));
    }
}
