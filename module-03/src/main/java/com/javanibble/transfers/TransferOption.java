package com.javanibble.transfers;

/**
 * Yes/no facts about a transfer. A transfer holds any combination of them, which the wire carries as the
 * {@code TransferFlags} bit set (Module 3.4).
 */
public enum TransferOption {
    URGENT,
    INSTANT,
    PAYEE_CONFIRMED,
    SANCTIONS_CHECKED
}
