package com.javanibble.gateway;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;

/**
 * A message as the gateway saw it: its identity from the header and every value as text, keyed by a path.
 * <p>
 * Paths read like the schema: {@code amount.mantissa} for a composite member and {@code splits[1].accountId} for a
 * group element. The map keeps wire order, so Module 10.3 can show that the on-the-fly decoder visits fields exactly
 * as they are laid out: block fields, then groups, then variable-length data.
 *
 * @param name          the message name from the schema
 * @param templateId    the template id from the header
 * @param schemaId      the schema id from the header
 * @param version       the schema version from the header (the acting version)
 * @param encodedLength the bytes read, header included
 * @param fields        every value as text, in wire order
 */
public record InspectedMessage(
        String name,
        int templateId,
        int schemaId,
        int version,
        int encodedLength,
        Map<String, String> fields) {

    public InspectedMessage {
        Objects.requireNonNull(name, "name");
        fields = Collections.unmodifiableMap(new LinkedHashMap<>(fields));
    }

    /** The value at a path, or an exception that names the message and the path. */
    public String field(String path) {
        String value = fields.get(path);
        if (value == null) {
            throw new IllegalArgumentException("No field '" + path + "' in " + name);
        }
        return value;
    }
}
