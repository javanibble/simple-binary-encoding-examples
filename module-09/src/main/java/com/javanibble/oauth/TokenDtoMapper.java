package com.javanibble.oauth;

import java.time.Duration;
import java.time.Instant;
import java.util.List;
import java.util.Objects;

import org.agrona.DirectBuffer;
import org.agrona.MutableDirectBuffer;

import com.javanibble.oauth.sbe.AccessTokenIssuedDto;
import com.javanibble.oauth.sbe.TokenType;
import com.javanibble.oauth.sbe.common.BooleanType;
import com.javanibble.oauth.sbe.common.MessageHeaderDecoder;

/**
 * Maps {@link AccessToken} to the generated {@code AccessTokenIssuedDto} and lets the DTO do the encoding.
 * <p>
 * Design choices that make it a good subject for the lessons (Module 9.2):
 * <ul>
 *   <li>Groups become {@code List}s of nested DTOs and var data becomes {@code String}s, so there is no order to
 *       get wrong: the DTO's {@code encodeWith} writes everything in schema order.</li>
 *   <li>The price is allocation: a DTO per message, a nested DTO per group element, a String per text, and
 *       {@code encodeWithHeaderWith} creates new encoders on every call.</li>
 *   <li>DTOs read without a header: {@link #decode} reads the header itself and passes block length and version.</li>
 * </ul>
 */
public final class TokenDtoMapper {

    private final MessageHeaderDecoder header = new MessageHeaderDecoder();

    public AccessTokenIssuedDto toDto(AccessToken token) {
        Objects.requireNonNull(token, "token");
        AccessTokenIssuedDto dto = new AccessTokenIssuedDto();
        dto.tokenId(token.tokenId());
        dto.clientId(token.clientId());
        dto.issuedAtEpochMillis(token.issuedAt().toEpochMilli());
        dto.expiresInSeconds(token.expiresIn().toSeconds());
        dto.tokenType(TokenType.valueOf(token.kind().name()));
        dto.native_(token.nativeApp() ? BooleanType.TRUE : BooleanType.FALSE);
        dto.scopes(token.scopes().stream().map(scope -> {
            AccessTokenIssuedDto.ScopesDto element = new AccessTokenIssuedDto.ScopesDto();
            element.scope(scope);
            return element;
        }).toList());
        dto.audiences(token.audiences().stream().map(audience -> {
            AccessTokenIssuedDto.AudiencesDto element = new AccessTokenIssuedDto.AudiencesDto();
            element.audience(audience);
            return element;
        }).toList());
        dto.subject(token.subject());
        return dto;
    }

    public AccessToken fromDto(AccessTokenIssuedDto dto) {
        Objects.requireNonNull(dto, "dto");
        List<String> scopes = dto.scopes().stream().map(AccessTokenIssuedDto.ScopesDto::scope).toList();
        List<String> audiences = dto.audiences().stream().map(AccessTokenIssuedDto.AudiencesDto::audience).toList();
        return new AccessToken(dto.tokenId(), dto.clientId(), Instant.ofEpochMilli(dto.issuedAtEpochMillis()),
            Duration.ofSeconds(dto.expiresInSeconds()), AccessToken.Kind.valueOf(dto.tokenType().name()),
            dto.native_() == BooleanType.TRUE, scopes, audiences, dto.subject());
    }

    /** Writes header and message at {@code offset}; returns the number of bytes written. */
    public int encode(AccessToken token, MutableDirectBuffer buffer, int offset) {
        return AccessTokenIssuedDto.encodeWithHeaderWith(toDto(token), buffer, offset);
    }

    public AccessToken decode(DirectBuffer buffer, int offset) {
        header.wrap(buffer, offset);
        return fromDto(AccessTokenIssuedDto.decodeFrom(
            buffer, offset + MessageHeaderDecoder.ENCODED_LENGTH, header.blockLength(), header.version()));
    }
}
