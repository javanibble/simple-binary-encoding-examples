package com.javanibble.transfers;

import java.util.Objects;
import java.util.regex.Pattern;

/**
 * One side of a transfer: an account (IBAN), its bank (BIC) and the bank's country.
 * <p>
 * It is sent as the {@code Party} composite, which the schema uses twice through {@code <ref>} inside
 * {@code Route} (Module 3.5).
 *
 * @param iban    the account, up to 34 characters, without spaces
 * @param bic     the bank identifier, 8 or 11 characters
 * @param country ISO 3166 two-letter country code of the bank
 */
public record Party(String iban, String bic, String country) {

    private static final Pattern IBAN = Pattern.compile("[A-Z]{2}\\d{2}[A-Z0-9]{11,30}");
    private static final Pattern BIC = Pattern.compile("[A-Z]{6}[A-Z0-9]{2}([A-Z0-9]{3})?");
    private static final Pattern COUNTRY = Pattern.compile("[A-Z]{2}");

    public Party {
        Objects.requireNonNull(iban, "iban");
        Objects.requireNonNull(bic, "bic");
        Objects.requireNonNull(country, "country");
        if (!IBAN.matcher(iban).matches()) {
            throw new IllegalArgumentException("Not an IBAN: " + iban);
        }
        if (!BIC.matcher(bic).matches()) {
            throw new IllegalArgumentException("Not a BIC: " + bic);
        }
        if (!COUNTRY.matcher(country).matches()) {
            throw new IllegalArgumentException("Not a country code: " + country);
        }
    }
}
