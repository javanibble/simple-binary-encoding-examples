package com.javanibble.consents;

import java.util.List;
import java.util.Set;

/**
 * What a consumer built against schema version 0 can see of a consent, whichever version was sent.
 * <p>
 * It has no fields for what version 1 added. A state or permission it doesn't know is reported as
 * {@code "UNKNOWN"} or simply missing, never as an error (Module 7.2 and 7.4).
 *
 * @param consentId   unique id of the consent
 * @param customerId  the customer
 * @param state       the state's name, or {@code UNKNOWN} for a value added after version 0
 * @param permissions the names of the permissions version 0 knows
 * @param ibans       the accounts covered
 * @param tppName     the provider's name
 */
public record LegacyConsent(long consentId, long customerId, String state, Set<String> permissions, List<String> ibans,
                            String tppName) {

    public LegacyConsent {
        permissions = Set.copyOf(permissions);
        ibans = List.copyOf(ibans);
    }
}
