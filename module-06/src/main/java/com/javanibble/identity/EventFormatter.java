package com.javanibble.identity;

import java.util.Objects;

import org.agrona.DirectBuffer;

import com.javanibble.identity.sbe.LoginFailedDecoder;
import com.javanibble.identity.sbe.LoginSucceededDecoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.SessionEndedDecoder;
import com.javanibble.identity.sbe.TokenIssuedDecoder;

/**
 * Turns any identity message into one line of text for a log, without building domain objects.
 * <p>
 * It relies on the {@code appendTo(StringBuilder)} method every generated decoder has, and reuses one
 * {@link StringBuilder}, so formatting costs one String per line (Module 6.4). Unknown messages are described by
 * their header instead of throwing, because a log line must never break the caller.
 */
public final class EventFormatter {

    private final StringBuilder line = new StringBuilder(256);
    private final MessageHeaderDecoder header = new MessageHeaderDecoder();
    private final LoginSucceededDecoder loginSucceeded = new LoginSucceededDecoder();
    private final LoginFailedDecoder loginFailed = new LoginFailedDecoder();
    private final TokenIssuedDecoder tokenIssued = new TokenIssuedDecoder();
    private final SessionEndedDecoder sessionEnded = new SessionEndedDecoder();

    public String format(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        line.setLength(0);
        header.wrap(buffer, offset);
        if (header.schemaId() != MessageHeaderDecoder.SCHEMA_ID) {
            return line.append("[unknown schemaId=").append(header.schemaId())
                .append(" templateId=").append(header.templateId()).append(']').toString();
        }

        switch (header.templateId()) {
            case LoginSucceededDecoder.TEMPLATE_ID -> loginSucceeded.wrapAndApplyHeader(buffer, offset, header).appendTo(line);
            case LoginFailedDecoder.TEMPLATE_ID -> loginFailed.wrapAndApplyHeader(buffer, offset, header).appendTo(line);
            case TokenIssuedDecoder.TEMPLATE_ID -> tokenIssued.wrapAndApplyHeader(buffer, offset, header).appendTo(line);
            case SessionEndedDecoder.TEMPLATE_ID -> sessionEnded.wrapAndApplyHeader(buffer, offset, header).appendTo(line);
            default -> line.append("[unknown templateId=").append(header.templateId()).append(']');
        }
        return line.toString();
    }
}
