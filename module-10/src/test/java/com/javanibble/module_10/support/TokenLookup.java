package com.javanibble.module_10.support;

import java.util.List;

import uk.co.real_logic.sbe.ir.Signal;
import uk.co.real_logic.sbe.ir.Token;

/**
 * Small queries over a token list, so the IR tests read as statements about the schema.
 */
public final class TokenLookup {

    private TokenLookup() {
    }

    /** The index of the first token with this signal and name. */
    public static int indexOf(List<Token> tokens, Signal signal, String name) {
        for (int i = 0; i < tokens.size(); i++) {
            Token token = tokens.get(i);
            if (token.signal() == signal && token.name().equals(name)) {
                return i;
            }
        }
        throw new IllegalArgumentException("No " + signal + " token named " + name);
    }

    /** The first token with this signal and name. */
    public static Token first(List<Token> tokens, Signal signal, String name) {
        return tokens.get(indexOf(tokens, signal, name));
    }
}
