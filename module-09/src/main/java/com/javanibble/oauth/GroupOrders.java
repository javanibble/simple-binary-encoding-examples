package com.javanibble.oauth;

import java.util.Arrays;
import java.util.List;
import java.util.Objects;

import uk.co.real_logic.sbe.codec.java.GroupOrder;

/**
 * Reads the {@link GroupOrder} annotation that SbeTool puts on a codec when
 * {@code sbe.java.generate.group-order.annotation=true} (Module 9.3).
 * <p>
 * The annotation lists a message's group flyweight classes in schema order: the order in which they must be
 * written and read. Tools that walk codecs by reflection – generic test-data builders, documentation generators –
 * can use it instead of hard-coding the order.
 */
public final class GroupOrders {

    private GroupOrders() {
    }

    /** The simple names of the codec's groups, in schema order; empty if the class has no annotation. */
    public static List<String> of(Class<?> codec) {
        Objects.requireNonNull(codec, "codec");
        GroupOrder order = codec.getAnnotation(GroupOrder.class);
        return order == null ? List.of() : Arrays.stream(order.value()).map(Class::getSimpleName).toList();
    }
}
