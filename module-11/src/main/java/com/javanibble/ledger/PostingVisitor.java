package com.javanibble.ledger;

import org.agrona.DirectBuffer;

/**
 * Receives each posting where it lies in a buffer, without copying or decoding it into an object.
 * <p>
 * This is the allocation-free way to read a journal (Module 11.4): the visitor wraps its own flyweight over
 * {@code buffer} at {@code offset}, reads the fields it needs and keeps nothing that points into the buffer.
 */
@FunctionalInterface
public interface PostingVisitor {

    void onPosting(DirectBuffer buffer, int offset);
}
