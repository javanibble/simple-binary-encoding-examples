package com.javanibble.module_09.section_04;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Method;
import java.util.Arrays;

import org.agrona.ExpandableArrayBuffer;
import org.junit.jupiter.api.Test;

import com.javanibble.module_09.support.SampleTokens;
import com.javanibble.oauth.TokenDtoMapper;
import com.javanibble.oauth.sbe.AccessTokenIssuedDecoder;
import com.javanibble.oauth.sbe.AccessTokenIssuedEncoder;
import com.javanibble.oauth.sbe.TokenType;
import com.javanibble.oauth.sbe.common.BooleanType;
import com.javanibble.oauth.sbe.common.MessageHeaderDecoder;

/**
 * Module 9.4 lab – {@code sbe.keyword.append.token} and {@code sbe.types.package.override}.
 * <ul>
 *   <li>A field named after a Java keyword ({@code native}) is always a schema warning; with
 *       {@code sbe.keyword.append.token=_} the generator names its methods {@code native_}.</li>
 *   <li>Without the token SbeTool refuses the name, so other languages' keywords can stop your build too.</li>
 *   <li>{@code <types package="...">} puts those types in their own Java package, but only with
 *       {@code sbe.types.package.override=true}; the messages stay in the schema's package.</li>
 * </ul>
 * Prefer names that are not keywords in any target language; use the token when the wire names are fixed.
 */
class KeywordsAndPackagesTest {

    @Test
    void theKeywordGetsASuffix() {
        assertThat(methodNames(AccessTokenIssuedEncoder.class)).contains("native_").doesNotContain("native");
        assertThat(AccessTokenIssuedEncoder.native_Id()).isEqualTo(6); // static helpers carry the suffix too
    }

    @Test
    void evenToStringUsesTheSuffixedName() {
        ExpandableArrayBuffer buffer = SampleTokens.newBuffer();
        new TokenDtoMapper().encode(SampleTokens.mobileApp(), buffer, 0);

        AccessTokenIssuedDecoder decoder = new AccessTokenIssuedDecoder().wrapAndApplyHeader(buffer, 0, new MessageHeaderDecoder());

        assertThat(decoder.native_()).isEqualTo(BooleanType.TRUE);
        // The wire carries no names at all; only Java code, toString included, sees the suffix.
        assertThat(decoder.toString()).contains("native_=TRUE");
    }

    @Test
    void sharedTypesHaveTheirOwnPackage() {
        assertThat(BooleanType.class.getPackageName()).isEqualTo("com.javanibble.oauth.sbe.common");
        assertThat(MessageHeaderDecoder.class.getPackageName()).isEqualTo("com.javanibble.oauth.sbe.common");
    }

    @Test
    void messagesAndLocalTypesStayInTheSchemaPackage() {
        assertThat(AccessTokenIssuedEncoder.class.getPackageName()).isEqualTo("com.javanibble.oauth.sbe");
        assertThat(TokenType.class.getPackageName()).isEqualTo("com.javanibble.oauth.sbe"); // a <types> without package
    }

    private static String[] methodNames(Class<?> type) {
        return Arrays.stream(type.getMethods()).map(Method::getName).distinct().toArray(String[]::new);
    }
}
