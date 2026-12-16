package com.javanibble.ledger;

/**
 * Thrown when a posting does not fit in a journal: a memory-mapped file has a fixed size (Module 11.3).
 */
public final class JournalFullException extends RuntimeException {

    private final int capacity;

    public JournalFullException(int capacity) {
        super("Journal is full: capacity=" + capacity + " postings");
        this.capacity = capacity;
    }

    public int capacity() {
        return capacity;
    }
}
