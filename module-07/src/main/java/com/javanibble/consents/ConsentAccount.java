package com.javanibble.consents;

import java.util.Objects;
import java.util.Optional;

/**
 * One account a consent covers: an element of the {@code accounts} group. The currency was added to the group in
 * version 1, so it is empty when the message came from a version 0 producer (Module 7.3).
 *
 * @param iban     the account
 * @param currency ISO 4217 code of the account, if the producer sent one
 */
public record ConsentAccount(String iban, Optional<String> currency) {

    public ConsentAccount {
        Objects.requireNonNull(iban, "iban");
        Objects.requireNonNull(currency, "currency");
        if (iban.isBlank() || iban.length() > 34) {
            throw new IllegalArgumentException("iban must be 1 to 34 characters: " + iban);
        }
        currency.ifPresent(code -> {
            if (!code.matches("[A-Z]{3}")) {
                throw new IllegalArgumentException("currency must be three upper-case letters: " + code);
            }
        });
    }

    public static ConsentAccount of(String iban, String currency) {
        return new ConsentAccount(iban, Optional.of(currency));
    }
}
