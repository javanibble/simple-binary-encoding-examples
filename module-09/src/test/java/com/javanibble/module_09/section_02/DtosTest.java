package com.javanibble.module_09.section_02;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.agrona.ExpandableArrayBuffer;
import org.agrona.concurrent.UnsafeBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_09.support.SampleTokens;
import com.javanibble.oauth.AccessToken;
import com.javanibble.oauth.TokenDtoMapper;
import com.javanibble.oauth.sbe.AccessTokenIssuedDecoder;
import com.javanibble.oauth.sbe.AccessTokenIssuedDto;
import com.javanibble.oauth.sbe.TokenType;
import com.javanibble.oauth.sbe.common.BooleanType;
import com.javanibble.oauth.sbe.common.MessageHeaderDecoder;
import com.javanibble.oauth.sbe.common.MessageHeaderEncoder;

/**
 * Module 9.2 lab – {@code sbe.java.generate.dtos=true}.
 * <ul>
 *   <li>Each message gets a mutable XxxDto with a field per schema field, a List per group and a String per var data.</li>
 *   <li>Static helpers move a DTO to and from a buffer: {@code encodeWith}, {@code encodeWithHeaderWith},
 *       {@code decodeFrom}, {@code bytes}, {@code bytesWithHeader}.</li>
 *   <li>There is no order to get wrong, and {@code computeEncodedLength()} sizes the buffer up front.</li>
 *   <li>DTOs allocate on every message and have no equals(): use them at the edges, not on the hot path.</li>
 * </ul>
 * DTOs and flyweights produce the same bytes, so a system can use each where it fits.
 */
class DtosTest {

    private final ExpandableArrayBuffer buffer = SampleTokens.newBuffer();
    private final TokenDtoMapper mapper = new TokenDtoMapper();

    @Test
    void aDtoIsAPlainMutableObject() {
        AccessTokenIssuedDto dto = new AccessTokenIssuedDto();
        dto.tokenId(9001L);
        dto.tokenType(TokenType.BEARER);
        dto.native_(BooleanType.FALSE);
        dto.scopes(List.of());
        dto.audiences(List.of());
        dto.subject("user:jane");

        assertThat(dto.tokenId()).isEqualTo(9001L);
        assertThat(dto.toString()).contains("tokenId=9001", "subject='user:jane'");
    }

    @Test
    void groupsBecomeLists() {
        AccessTokenIssuedDto dto = mapper.toDto(SampleTokens.mobileApp());

        assertThat(dto.scopes()).extracting(AccessTokenIssuedDto.ScopesDto::scope)
            .containsExactly("accounts:read", "payments:write");
    }

    @Test
    void theDtoKnowsItsLength() {
        AccessTokenIssuedDto dto = mapper.toDto(SampleTokens.mobileApp());

        int written = AccessTokenIssuedDto.encodeWithHeaderWith(dto, buffer, 0);

        assertThat(written).isEqualTo(MessageHeaderEncoder.ENCODED_LENGTH + dto.computeEncodedLength());
        assertThat(AccessTokenIssuedDto.bytesWithHeader(dto)).hasSize(written);
    }

    @Test
    void decodeFromNeedsTheBlockLengthAndVersion() {
        int written = mapper.encode(SampleTokens.mobileApp(), buffer, 0);
        MessageHeaderDecoder header = new MessageHeaderDecoder().wrap(buffer, 0);

        AccessTokenIssuedDto dto = AccessTokenIssuedDto.decodeFrom(
            buffer, MessageHeaderDecoder.ENCODED_LENGTH, header.blockLength(), header.version());

        assertThat(dto.subject()).isEqualTo("user:jane");
        assertThat(written).isEqualTo(MessageHeaderDecoder.ENCODED_LENGTH + dto.computeEncodedLength());
    }

    @Test
    void theBytesMatchTheFlyweights() {
        byte[] fromDto = AccessTokenIssuedDto.bytesWithHeader(mapper.toDto(SampleTokens.mobileApp()));

        AccessTokenIssuedDecoder decoder = new AccessTokenIssuedDecoder()
            .wrapAndApplyHeader(new UnsafeBuffer(fromDto), 0, new MessageHeaderDecoder());

        assertThat(decoder.tokenId()).isEqualTo(9001L);
        assertThat(decoder.native_()).isEqualTo(BooleanType.TRUE);
    }

    @Test
    void dtosHaveNoValueEquality() {
        AccessTokenIssuedDto one = mapper.toDto(SampleTokens.mobileApp());
        AccessTokenIssuedDto two = mapper.toDto(SampleTokens.mobileApp());

        assertThat(one).isNotEqualTo(two);                    // Object.equals: identity
        assertThat(one.toString()).isEqualTo(two.toString()); // same content
    }

    @Test
    void theMapperRoundTrips() {
        mapper.encode(SampleTokens.mobileApp(), buffer, 0);

        AccessToken decoded = mapper.decode(buffer, 0);

        assertThat(decoded).isEqualTo(SampleTokens.mobileApp());
    }
}
