package com.javanibble.identity;

import java.nio.charset.StandardCharsets;
import java.util.Objects;

/**
 * The rule for user names, which travel as short ASCII var data with a one-byte length.
 */
final class Usernames {

    private Usernames() {
    }

    static void requireValid(String username) {
        Objects.requireNonNull(username, "username");
        if (username.isEmpty() || username.length() > 254 || !StandardCharsets.US_ASCII.newEncoder().canEncode(username)) {
            throw new IllegalArgumentException("username must be 1 to 254 ASCII characters: " + username);
        }
    }
}
