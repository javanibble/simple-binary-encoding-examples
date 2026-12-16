package com.javanibble.identity;

import java.time.Duration;
import java.time.Instant;
import java.util.EnumSet;
import java.util.Objects;
import java.util.Set;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.identity.sbe.FailureReason;
import com.javanibble.identity.sbe.LoginFailedDecoder;
import com.javanibble.identity.sbe.LoginFailedEncoder;
import com.javanibble.identity.sbe.LoginSucceededDecoder;
import com.javanibble.identity.sbe.LoginSucceededEncoder;
import com.javanibble.identity.sbe.MessageHeaderDecoder;
import com.javanibble.identity.sbe.MessageHeaderEncoder;
import com.javanibble.identity.sbe.ScopesDecoder;
import com.javanibble.identity.sbe.SessionEndedDecoder;
import com.javanibble.identity.sbe.SessionEndedEncoder;
import com.javanibble.identity.sbe.TokenIssuedDecoder;
import com.javanibble.identity.sbe.TokenIssuedEncoder;

/**
 * Encodes any {@link IdentityEvent} and decodes whatever identity message a buffer holds.
 * <p>
 * Design choices that make it a good subject for the lessons:
 * <ul>
 *   <li>One header encoder and decoder serve all four messages, because they share the schema's header
 *       (Module 6.1).</li>
 *   <li>{@link #decode} reads the header first and dispatches on the template id; it checks the schema id too and
 *       throws {@link UnknownMessageException} for anything else (Module 6.2).</li>
 *   <li>It keeps one flyweight per message type, created once, so dispatching allocates nothing but the result.</li>
 * </ul>
 */
public final class IdentityEventCodec {

    private final MessageHeaderEncoder headerEncoder = new MessageHeaderEncoder();
    private final MessageHeaderDecoder headerDecoder = new MessageHeaderDecoder();
    private final LoginSucceededEncoder loginSucceededEncoder = new LoginSucceededEncoder();
    private final LoginSucceededDecoder loginSucceededDecoder = new LoginSucceededDecoder();
    private final LoginFailedEncoder loginFailedEncoder = new LoginFailedEncoder();
    private final LoginFailedDecoder loginFailedDecoder = new LoginFailedDecoder();
    private final TokenIssuedEncoder tokenIssuedEncoder = new TokenIssuedEncoder();
    private final TokenIssuedDecoder tokenIssuedDecoder = new TokenIssuedDecoder();
    private final SessionEndedEncoder sessionEndedEncoder = new SessionEndedEncoder();
    private final SessionEndedDecoder sessionEndedDecoder = new SessionEndedDecoder();

    /** Writes the header and the event at {@code offset}; returns the number of bytes written. */
    public int encode(IdentityEvent event, MutableDirectBuffer buffer, int offset) {
        Objects.requireNonNull(event, "event");
        Objects.requireNonNull(buffer, "buffer");

        int bodyLength = switch (event) {
            case LoginSucceeded e -> loginSucceededEncoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
                .userId(e.userId())
                .sessionId(e.sessionId())
                .atEpochMillis(e.at().toEpochMilli())
                .username(e.username())
                .encodedLength();
            case LoginFailed e -> loginFailedEncoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
                .atEpochMillis(e.at().toEpochMilli())
                .reason(FailureReason.valueOf(e.reason().name()))
                .username(e.username())
                .encodedLength();
            case TokenIssued e -> {
                TokenIssuedEncoder encoder = tokenIssuedEncoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
                    .userId(e.userId())
                    .issuedAtEpochMillis(e.at().toEpochMilli())
                    .expiresInSeconds(e.expiresIn().toSeconds());
                encoder.scopes().clear()
                    .accountsRead(e.scopes().contains(TokenIssued.Scope.ACCOUNTS_READ))
                    .paymentsWrite(e.scopes().contains(TokenIssued.Scope.PAYMENTS_WRITE))
                    .consentsManage(e.scopes().contains(TokenIssued.Scope.CONSENTS_MANAGE));
                yield encoder.tokenId(e.tokenId()).encodedLength();
            }
            case SessionEnded e -> sessionEndedEncoder.wrapAndApplyHeader(buffer, offset, headerEncoder)
                .sessionId(e.sessionId())
                .atEpochMillis(e.at().toEpochMilli())
                .encodedLength();
        };
        return MessageHeaderEncoder.ENCODED_LENGTH + bodyLength;
    }

    /** Reads whichever identity event starts at {@code offset}. */
    public IdentityEvent decode(DirectBuffer buffer, int offset) {
        Objects.requireNonNull(buffer, "buffer");
        headerDecoder.wrap(buffer, offset);
        int schemaId = headerDecoder.schemaId();
        int templateId = headerDecoder.templateId();
        if (schemaId != MessageHeaderDecoder.SCHEMA_ID) {
            throw new UnknownMessageException(schemaId, templateId);
        }

        return switch (templateId) {
            case LoginSucceededDecoder.TEMPLATE_ID -> {
                LoginSucceededDecoder d = loginSucceededDecoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
                yield new LoginSucceeded(d.userId(), d.sessionId(), Instant.ofEpochMilli(d.atEpochMillis()), d.username());
            }
            case LoginFailedDecoder.TEMPLATE_ID -> {
                LoginFailedDecoder d = loginFailedDecoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
                yield new LoginFailed(Instant.ofEpochMilli(d.atEpochMillis()),
                    LoginFailed.Reason.valueOf(d.reason().name()), d.username());
            }
            case TokenIssuedDecoder.TEMPLATE_ID -> {
                TokenIssuedDecoder d = tokenIssuedDecoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
                yield new TokenIssued(d.userId(), Instant.ofEpochMilli(d.issuedAtEpochMillis()),
                    Duration.ofSeconds(d.expiresInSeconds()), scopes(d.scopes()), d.tokenId());
            }
            case SessionEndedDecoder.TEMPLATE_ID -> {
                SessionEndedDecoder d = sessionEndedDecoder.wrapAndApplyHeader(buffer, offset, headerDecoder);
                yield new SessionEnded(d.sessionId(), Instant.ofEpochMilli(d.atEpochMillis()));
            }
            default -> throw new UnknownMessageException(schemaId, templateId);
        };
    }

    private static Set<TokenIssued.Scope> scopes(ScopesDecoder decoder) {
        EnumSet<TokenIssued.Scope> scopes = EnumSet.noneOf(TokenIssued.Scope.class);
        if (decoder.accountsRead()) {
            scopes.add(TokenIssued.Scope.ACCOUNTS_READ);
        }
        if (decoder.paymentsWrite()) {
            scopes.add(TokenIssued.Scope.PAYMENTS_WRITE);
        }
        if (decoder.consentsManage()) {
            scopes.add(TokenIssued.Scope.CONSENTS_MANAGE);
        }
        return scopes;
    }
}
