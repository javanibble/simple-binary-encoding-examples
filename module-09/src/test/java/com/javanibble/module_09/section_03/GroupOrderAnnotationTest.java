package com.javanibble.module_09.section_03;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import uk.co.real_logic.sbe.codec.java.GroupOrder;

import com.javanibble.oauth.GroupOrders;
import com.javanibble.oauth.sbe.AccessTokenIssuedDecoder;
import com.javanibble.oauth.sbe.AccessTokenIssuedEncoder;
import com.javanibble.oauth.sbe.TokenRevokedEncoder;

/**
 * Module 9.3 lab – {@code sbe.java.generate.group-order.annotation=true}.
 * <ul>
 *   <li>Codecs with groups get {@code @GroupOrder({...})}, listing the group flyweight classes in schema order.</li>
 *   <li>The annotation is retained at runtime, so reflection can read it.</li>
 *   <li>Messages without groups get no annotation.</li>
 * </ul>
 * Use it in tools that must walk any codec in the right order without knowing the schema.
 */
class GroupOrderAnnotationTest {

    @Test
    void theEncoderListsItsGroupsInOrder() {
        GroupOrder order = AccessTokenIssuedEncoder.class.getAnnotation(GroupOrder.class);

        assertThat(order.value()).containsExactly(
            AccessTokenIssuedEncoder.ScopesEncoder.class,
            AccessTokenIssuedEncoder.AudiencesEncoder.class);
    }

    @Test
    void theDecoderHasItToo() {
        assertThat(GroupOrders.of(AccessTokenIssuedDecoder.class)).containsExactly("ScopesDecoder", "AudiencesDecoder");
    }

    @Test
    void noGroupsNoAnnotation() {
        assertThat(TokenRevokedEncoder.class.isAnnotationPresent(GroupOrder.class)).isFalse();
        assertThat(GroupOrders.of(TokenRevokedEncoder.class)).isEmpty();
    }

    @Test
    void theAnnotationTypeComesFromSbeTool() {
        // The generated code refers to uk.co.real_logic.sbe.codec.java.GroupOrder, so sbe-tool (not only Agrona)
        // must be on the runtime classpath when this option is on.
        assertThat(GroupOrder.class.getPackageName()).isEqualTo("uk.co.real_logic.sbe.codec.java");
    }
}
